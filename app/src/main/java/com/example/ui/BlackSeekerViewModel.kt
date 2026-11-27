package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiMarketAnalyst
import com.example.data.local.AnalysisRepository
import com.example.data.local.AppDatabase
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.DeltaExchangeRepository
import com.example.data.remote.DeltaProductDto
import com.example.domain.analysis.ComputedMarketSnapshot
import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.AnnotationLayer
import com.example.domain.model.Candle
import com.example.domain.model.ChartAnnotationSet
import com.example.domain.model.ChartTimeframe
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.MarketReport
import com.example.domain.model.SavedAnalysis
import com.example.security.ConnectionMode
import com.example.security.ConnectionState
import com.example.security.CredentialVault
import com.example.security.DeltaRegion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "BlackSeekerVM"

enum class MainTab(val route: String, val label: String) {
    ANALYZER("analyzer", "AI ANALYZER"),
    CHARTS("charts", "CHARTS"),
    HISTORY("history", "HISTORY")
}

sealed interface ApiSetupStatus {
    data object Idle : ApiSetupStatus
    data object Testing : ApiSetupStatus
    data class Success(val message: String) : ApiSetupStatus
    data class Error(val message: String) : ApiSetupStatus
}

data class AnalyzerUiState(
    val messages: List<ChatMessageItem> = emptyList(),
    val isAnalyzing: Boolean = false,
    val progressStep: String = "",
    val activeAnalysisId: String? = null,
    val activeSymbol: String? = null,
    val activeTimeframe: ChartTimeframe = ChartTimeframe.M15,
    val errorMessage: String? = null,
    val livePairSuggestions: List<String> = listOf("BTCUSD", "ETHUSD", "XRPUSD", "SOLUSD", "DOGEUSD")
)

data class ChartUiState(
    val analysisId: String? = null,
    val symbol: String? = null,
    val currentPrice: Double = 0.0,
    val originalTimeframe: ChartTimeframe = ChartTimeframe.M15,
    val selectedTimeframe: ChartTimeframe = ChartTimeframe.M15,
    val candles: List<Candle> = emptyList(),
    val annotations: ChartAnnotationSet? = null,
    val enabledLayers: Set<AnnotationLayer> = AnnotationLayer.entries.toSet(),
    val isLoadingTimeframe: Boolean = false,
    val errorMessage: String? = null
)

class BlackSeekerViewModel(application: Application) : AndroidViewModel(application) {

    private val vault = CredentialVault(application)
    private val deltaRepo = DeltaExchangeRepository(vault)
    private val geminiAnalyst = GeminiMarketAnalyst()
    private val analysisRepo = AnalysisRepository(AppDatabase.getInstance(application).analysisDao())

    val connectionState: StateFlow<ConnectionState> = vault.connectionState

    val savedAnalyses: StateFlow<List<SavedAnalysis>> = analysisRepo.savedAnalyses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _showApiSetupScreen = MutableStateFlow(!vault.connectionState.value.setupCompleted)
    val showApiSetupScreen: StateFlow<Boolean> = _showApiSetupScreen.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.ANALYZER)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _apiSetupStatus = MutableStateFlow<ApiSetupStatus>(ApiSetupStatus.Idle)
    val apiSetupStatus: StateFlow<ApiSetupStatus> = _apiSetupStatus.asStateFlow()

    private val _analyzerState = MutableStateFlow(AnalyzerUiState())
    val analyzerState: StateFlow<AnalyzerUiState> = _analyzerState.asStateFlow()

    private val _chartState = MutableStateFlow(ChartUiState())
    val chartState: StateFlow<ChartUiState> = _chartState.asStateFlow()

    private var activeProduct: DeltaProductDto? = null
    private var activeSnapshot: ComputedMarketSnapshot? = null
    private var activeReport: MarketReport? = null
    private var originalCandles: List<Candle> = emptyList()
    private var originalAnnotations: ChartAnnotationSet? = null

    init {
        refreshLiveSuggestions()
    }

    private fun refreshLiveSuggestions() {
        viewModelScope.launch {
            val products = deltaRepo.getLiveProducts().getOrNull().orEmpty()
            if (products.isNotEmpty()) {
                val preferred = listOf("BTCUSD", "ETHUSD", "XRPUSD", "SOLUSD", "DOGEUSD")
                val livePreferred = preferred.filter { sym ->
                    products.any { it.symbol.equals(sym, ignoreCase = true) }
                }
                if (livePreferred.isNotEmpty()) {
                    _analyzerState.update { it.copy(livePairSuggestions = livePreferred) }
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun openApiSetup() {
        _apiSetupStatus.value = ApiSetupStatus.Idle
        _showApiSetupScreen.value = true
    }

    fun closeApiSetup() {
        if (vault.connectionState.value.setupCompleted) {
            _showApiSetupScreen.value = false
        }
    }

    fun testAndConnectApi(apiKey: String, apiSecret: String, region: DeltaRegion) {
        viewModelScope.launch {
            _apiSetupStatus.value = ApiSetupStatus.Testing
            when (val res = deltaRepo.testAuthenticatedConnection(apiKey, apiSecret, region)) {
                is ConnectionTestResult.AuthenticatedSuccess -> {
                    _apiSetupStatus.value = ApiSetupStatus.Success(
                        "Connected to ${res.region.label} • ${res.balanceSummary} (${res.productCount} live pairs)"
                    )
                    refreshLiveSuggestions()
                    _showApiSetupScreen.value = false
                }
                is ConnectionTestResult.PublicFeedSuccess -> {
                    _apiSetupStatus.value = ApiSetupStatus.Success(
                        "Connected to ${res.region.label} Public Market Feed (${res.productCount} pairs)"
                    )
                    refreshLiveSuggestions()
                    _showApiSetupScreen.value = false
                }
                is ConnectionTestResult.Failure -> {
                    _apiSetupStatus.value = ApiSetupStatus.Error(res.reason)
                }
            }
        }
    }

    fun connectPublicFeed(region: DeltaRegion) {
        viewModelScope.launch {
            _apiSetupStatus.value = ApiSetupStatus.Testing
            when (val res = deltaRepo.connectPublicMarketFeed(region)) {
                is ConnectionTestResult.PublicFeedSuccess -> {
                    _apiSetupStatus.value = ApiSetupStatus.Success(
                        "Connected to ${res.region.label} Public Market Feed (${res.productCount} pairs)"
                    )
                    refreshLiveSuggestions()
                    _showApiSetupScreen.value = false
                }
                is ConnectionTestResult.AuthenticatedSuccess -> {
                    _apiSetupStatus.value = ApiSetupStatus.Success("Connected to ${res.region.label}")
                    _showApiSetupScreen.value = false
                }
                is ConnectionTestResult.Failure -> {
                    _apiSetupStatus.value = ApiSetupStatus.Error(res.reason)
                }
            }
        }
    }

    fun disconnectAndClearCredentials() {
        vault.clearCredentials()
        _apiSetupStatus.value = ApiSetupStatus.Idle
    }

    fun submitUserInput(rawInput: String) {
        val input = rawInput.trim()
        if (input.isBlank() || _analyzerState.value.isAnalyzing) return

        // Verify connection mode
        if (vault.connectionState.value.mode == ConnectionMode.DISCONNECTED) {
            _analyzerState.update {
                it.copy(errorMessage = "Delta Exchange is disconnected. Tap the status badge above to connect.")
            }
            return
        }

        val requestedTimeframe = extractRequestedTimeframe(input) ?: ChartTimeframe.M15
        val looksLikeNewAnalysis = shouldTreatAsNewAnalysis(input)

        if (looksLikeNewAnalysis || activeReport == null || activeSnapshot == null) {
            runFullMarketAnalysis(input, requestedTimeframe)
        } else {
            runFollowUpQuestion(input)
        }
    }

    fun analyzePairDirectly(symbol: String, timeframe: ChartTimeframe = ChartTimeframe.M15) {
        if (_analyzerState.value.isAnalyzing) return
        runFullMarketAnalysis("Analyze $symbol", timeframe)
    }

    private fun shouldTreatAsNewAnalysis(input: String): Boolean {
        val lower = input.lowercase()
        val hasAnalyzeVerb = listOf("analyze ", "analyse ", "scan ", "check ", "chart ").any { lower.startsWith(it) || lower.contains(" $it") }
        if (hasAnalyzeVerb) return true
        val words = input.trim().split(Regex("\\s+"))
        if (words.size <= 2 && input.any { it.isLetter() }) return true
        return false
    }

    private fun extractRequestedTimeframe(input: String): ChartTimeframe? {
        val lower = input.lowercase()
        return when {
            Regex("\\b1m\\b|1\\s*min").containsMatchIn(lower) -> ChartTimeframe.M1
            Regex("\\b3m\\b|3\\s*min").containsMatchIn(lower) -> ChartTimeframe.M3
            Regex("\\b5m\\b|5\\s*min").containsMatchIn(lower) -> ChartTimeframe.M5
            Regex("\\b15m\\b|15\\s*min").containsMatchIn(lower) -> ChartTimeframe.M15
            Regex("\\b30m\\b|30\\s*min").containsMatchIn(lower) -> ChartTimeframe.M30
            Regex("\\b1h\\b|1\\s*hour").containsMatchIn(lower) -> ChartTimeframe.H1
            Regex("\\b4h\\b|4\\s*hour").containsMatchIn(lower) -> ChartTimeframe.H4
            Regex("\\b1d\\b|daily|1\\s*day").containsMatchIn(lower) -> ChartTimeframe.D1
            else -> null
        }
    }

    private fun runFullMarketAnalysis(userQuery: String, timeframe: ChartTimeframe) {
        viewModelScope.launch {
            val userMsg = ChatMessageItem(
                id = UUID.randomUUID().toString(),
                role = "user",
                text = userQuery
            )
            _analyzerState.update {
                it.copy(
                    messages = it.messages + userMsg,
                    isAnalyzing = true,
                    progressStep = "Verifying trading pair on Delta Exchange...",
                    errorMessage = null
                )
            }

            try {
                // 1. Verify pair exists on Delta Exchange
                val product = deltaRepo.resolveTradingPair(userQuery).getOrElse { err ->
                    throw err
                }
                activeProduct = product

                // 2. Fetch live ticker, historical candles & L2 order book
                _analyzerState.update {
                    it.copy(progressStep = "Fetching live ${product.symbol} ticker, L2 book & ${timeframe.displayLabel} candles...")
                }
                val bundle = deltaRepo.fetchCompleteMarketBundle(product, timeframe).getOrElse { err ->
                    throw err
                }

                // 3. Perform quantitative ICT/SMC/liquidity/indicator calculation
                _analyzerState.update {
                    it.copy(progressStep = "Computing BSL/SSL liquidity, FVGs, Order Blocks & structure...")
                }
                val snapshot = MarketStructureEngine.analyzeMarketBundle(bundle, timeframe)
                activeSnapshot = snapshot

                // 4. Generate Gemini AI institutional analysis
                _analyzerState.update {
                    it.copy(progressStep = "Synthesizing Gemini AI verdict & risk-adjusted setup...")
                }
                val report = geminiAnalyst.generateStructuredReport(bundle, snapshot, userQuery)
                activeReport = report

                val analysisId = UUID.randomUUID().toString()
                val assistantMsg = ChatMessageItem(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = "Completed live ${product.symbol} (${timeframe.displayLabel}) analysis.",
                    report = report,
                    analysisId = analysisId
                )

                val updatedMessages = _analyzerState.value.messages + assistantMsg
                originalCandles = bundle.candles
                originalAnnotations = snapshot.annotations

                val saved = SavedAnalysis(
                    id = analysisId,
                    symbol = product.symbol,
                    timeframeCode = timeframe.apiCode,
                    currentPrice = bundle.currentPrice,
                    marketBias = report.marketBias,
                    verdict = report.finalTradeVerdict,
                    createdAtEpochMs = report.timestampEpochMs,
                    report = report,
                    candles = bundle.candles,
                    annotations = snapshot.annotations,
                    chatMessages = updatedMessages
                )
                analysisRepo.saveAnalysis(saved)

                _analyzerState.update {
                    it.copy(
                        messages = updatedMessages,
                        isAnalyzing = false,
                        progressStep = "",
                        activeAnalysisId = analysisId,
                        activeSymbol = product.symbol,
                        activeTimeframe = timeframe
                    )
                }

                _chartState.update {
                    it.copy(
                        analysisId = analysisId,
                        symbol = product.symbol,
                        currentPrice = bundle.currentPrice,
                        originalTimeframe = timeframe,
                        selectedTimeframe = timeframe,
                        candles = bundle.candles,
                        annotations = snapshot.annotations,
                        isLoadingTimeframe = false,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Analysis pipeline failed", e)
                val errText = e.localizedMessage ?: "Failed to analyze trading pair."
                val errMsg = ChatMessageItem(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = "Analysis error: $errText"
                )
                _analyzerState.update {
                    it.copy(
                        messages = it.messages + errMsg,
                        isAnalyzing = false,
                        progressStep = "",
                        errorMessage = errText
                    )
                }
            }
        }
    }

    private fun runFollowUpQuestion(question: String) {
        val snapshot = activeSnapshot ?: return
        val report = activeReport ?: return
        val analysisId = _analyzerState.value.activeAnalysisId

        viewModelScope.launch {
            val userMsg = ChatMessageItem(
                id = UUID.randomUUID().toString(),
                role = "user",
                text = question
            )
            val streamId = UUID.randomUUID().toString()
            val placeholderAssistant = ChatMessageItem(
                id = streamId,
                role = "assistant",
                text = ""
            )

            val historySnapshot = _analyzerState.value.messages
            _analyzerState.update {
                it.copy(
                    messages = it.messages + userMsg + placeholderAssistant,
                    isAnalyzing = true,
                    progressStep = "Analyzing follow-up on ${report.asset}...",
                    errorMessage = null
                )
            }

            try {
                geminiAnalyst.streamFollowUp(
                    snapshotSummary = snapshot.promptContextSummary,
                    priorReport = report,
                    history = historySnapshot,
                    question = question
                ).collect { partial ->
                    _analyzerState.update { state ->
                        state.copy(
                            messages = state.messages.map { msg ->
                                if (msg.id == streamId) msg.copy(text = partial) else msg
                            }
                        )
                    }
                }

                _analyzerState.update {
                    it.copy(isAnalyzing = false, progressStep = "")
                }

                if (analysisId != null) {
                    analysisRepo.updateChatMessages(analysisId, _analyzerState.value.messages)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up chat failed", e)
                val errText = e.localizedMessage ?: "Failed to answer follow-up question."
                _analyzerState.update { state ->
                    state.copy(
                        messages = state.messages.map { msg ->
                            if (msg.id == streamId) msg.copy(text = "Error: $errText") else msg
                        },
                        isAnalyzing = false,
                        progressStep = "",
                        errorMessage = errText
                    )
                }
            }
        }
    }

    fun switchChartTimeframe(newTimeframe: ChartTimeframe) {
        val state = _chartState.value
        val symbol = state.symbol ?: return
        if (state.selectedTimeframe == newTimeframe || state.isLoadingTimeframe) return

        // Restore original AI-analyzed timeframe cleanly without losing original annotations
        if (newTimeframe == state.originalTimeframe && originalCandles.isNotEmpty() && originalAnnotations != null) {
            _chartState.update {
                it.copy(
                    selectedTimeframe = newTimeframe,
                    candles = originalCandles,
                    annotations = originalAnnotations,
                    isLoadingTimeframe = false,
                    errorMessage = null
                )
            }
            return
        }

        viewModelScope.launch {
            _chartState.update {
                it.copy(
                    selectedTimeframe = newTimeframe,
                    isLoadingTimeframe = true,
                    errorMessage = null
                )
            }

            val candlesResult = deltaRepo.fetchCandles(symbol, newTimeframe)
            candlesResult.fold(
                onSuccess = { newCandles ->
                    val latestPrice = newCandles.lastOrNull()?.close ?: state.currentPrice
                    val recalculated = MarketStructureEngine.analyzeCandles(
                        symbol = symbol,
                        candles = newCandles,
                        timeframe = newTimeframe,
                        currentPrice = latestPrice,
                        isOriginalAnalysis = false,
                        recalculatedNote = "Recalculated structure on ${newTimeframe.displayLabel} (Original AI analysis was on ${state.originalTimeframe.displayLabel})"
                    )
                    _chartState.update {
                        it.copy(
                            candles = newCandles,
                            currentPrice = latestPrice,
                            annotations = recalculated.annotations,
                            isLoadingTimeframe = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _chartState.update {
                        it.copy(
                            isLoadingTimeframe = false,
                            errorMessage = err.localizedMessage ?: "Failed to load ${newTimeframe.displayLabel} candles."
                        )
                    }
                }
            )
        }
    }

    fun toggleAnnotationLayer(layer: AnnotationLayer) {
        _chartState.update { state ->
            val updated = if (layer in state.enabledLayers) {
                state.enabledLayers - layer
            } else {
                state.enabledLayers + layer
            }
            state.copy(enabledLayers = updated)
        }
    }

    fun reopenAnalysisInAnalyzer(saved: SavedAnalysis) {
        val tf = ChartTimeframe.fromCode(saved.timeframeCode)
        activeReport = saved.report
        originalCandles = saved.candles
        originalAnnotations = saved.annotations
        activeSnapshot = MarketStructureEngine.analyzeCandles(
            symbol = saved.symbol,
            candles = saved.candles,
            timeframe = tf,
            currentPrice = saved.currentPrice,
            isOriginalAnalysis = true
        )
        _analyzerState.update {
            it.copy(
                messages = saved.chatMessages.ifEmpty {
                    listOf(
                        ChatMessageItem(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            text = "Reopened saved analysis for ${saved.symbol}.",
                            report = saved.report,
                            analysisId = saved.id
                        )
                    )
                },
                activeAnalysisId = saved.id,
                activeSymbol = saved.symbol,
                activeTimeframe = tf,
                errorMessage = null
            )
        }
        _chartState.update {
            it.copy(
                analysisId = saved.id,
                symbol = saved.symbol,
                currentPrice = saved.currentPrice,
                originalTimeframe = tf,
                selectedTimeframe = tf,
                candles = saved.candles,
                annotations = saved.annotations,
                isLoadingTimeframe = false,
                errorMessage = null
            )
        }
        _selectedTab.value = MainTab.ANALYZER
    }

    fun openChartForSavedAnalysis(saved: SavedAnalysis) {
        val tf = ChartTimeframe.fromCode(saved.timeframeCode)
        originalCandles = saved.candles
        originalAnnotations = saved.annotations
        _chartState.update {
            it.copy(
                analysisId = saved.id,
                symbol = saved.symbol,
                currentPrice = saved.currentPrice,
                originalTimeframe = tf,
                selectedTimeframe = tf,
                candles = saved.candles,
                annotations = saved.annotations,
                isLoadingTimeframe = false,
                errorMessage = null
            )
        }
        _selectedTab.value = MainTab.CHARTS
    }

    fun openActiveChart() {
        _selectedTab.value = MainTab.CHARTS
    }

    fun deleteSavedAnalysis(id: String) {
        viewModelScope.launch {
            analysisRepo.deleteById(id)
        }
    }

    fun clearChatError() {
        _analyzerState.update { it.copy(errorMessage = null) }
    }
}
