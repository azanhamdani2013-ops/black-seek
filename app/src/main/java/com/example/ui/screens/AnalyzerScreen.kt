package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.MarketReport
import com.example.ui.AnalyzerUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberNeutral
import com.example.ui.theme.CrimsonBearish
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CyanVwap
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalCardElevated
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AnalyzerScreen(
    uiState: AnalyzerUiState,
    onSubmitQuery: (String) -> Unit,
    onQuickPairClick: (String) -> Unit,
    onOpenChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size, uiState.isAnalyzing) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Quick Pair Ticker Ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAIRS:",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            uiState.livePairSuggestions.forEach { symbol ->
                val isActive = symbol.equals(uiState.activeSymbol, ignoreCase = true)
                SuggestionChip(
                    onClick = { onQuickPairClick(symbol) },
                    enabled = !uiState.isAnalyzing,
                    label = {
                        Text(
                            text = symbol,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) EmeraldBright else TextPrimary
                        )
                    },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = if (isActive) EmeraldContainer else TerminalCard
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isActive) EmeraldPrimary else TerminalBorder
                    ),
                    modifier = Modifier.testTag("quick_pair_$symbol")
                )
            }
        }

        // Chat & Report Stream
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (uiState.messages.isEmpty() && !uiState.isAnalyzing) {
                EmptyAnalyzerWelcome(
                    suggestions = uiState.livePairSuggestions,
                    onQuickPairClick = onQuickPairClick,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                ) {
                    items(uiState.messages, key = { it.id }) { msg ->
                        ChatBubbleOrReport(
                            message = msg,
                            onOpenChart = onOpenChart
                        )
                    }

                    if (uiState.isAnalyzing) {
                        item(key = "analyzing_progress") {
                            AnalyzingProgressCard(stepText = uiState.progressStep)
                        }
                    }
                }
            }
        }

        // Error Banner if needed
        AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank()) {
            Surface(
                color = CrimsonContainer,
                border = BorderStroke(1.dp, CrimsonBearish.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = uiState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Bottom Message Input Bar
        Surface(
            color = TerminalSurface,
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Enter a trading pair to analyze...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    enabled = !uiState.isAnalyzing,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                val query = inputText
                                inputText = ""
                                onSubmitQuery(query)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = TerminalBorder,
                        focusedContainerColor = TerminalCard,
                        unfocusedContainerColor = TerminalCard
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analyzer_input")
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val query = inputText
                            inputText = ""
                            onSubmitQuery(query)
                        }
                    },
                    enabled = inputText.isNotBlank() && !uiState.isAnalyzing,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = ObsidianBlack,
                        disabledContainerColor = TerminalCardElevated,
                        disabledContentColor = TextMuted
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("analyzer_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send analysis request"
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyAnalyzerWelcome(
    suggestions: List<String>,
    onQuickPairClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(TerminalCard)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_terminal_hero),
                contentDescription = "Black Seeker AI Terminal",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ObsidianBlack.copy(alpha = 0.15f),
                                ObsidianBlack.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = "Institutional ICT & SMC Intelligence",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Type \"Analyze BTCUSD\" or tap any live Delta Exchange pair below. Black Seeker automatically fetches live ticker, L2 order book & candles.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = TerminalCard),
            border = BorderStroke(1.dp, TerminalBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "INSTANT LIVE SCANS",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestions.forEach { pair ->
                        Button(
                            onClick = { onQuickPairClick(pair) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldBright
                            ),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("welcome_scan_$pair")
                        ) {
                            Text(
                                text = "Analyze $pair",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyzingProgressCard(stepText: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalCard),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = EmeraldBright
            )
            Column {
                Text(
                    text = "BLACK SEEKER ENGINE ACTIVE",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
                Text(
                    text = stepText.ifBlank { "Analyzing live Delta Exchange market data..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ChatBubbleOrReport(
    message: ChatMessageItem,
    onOpenChart: () -> Unit
) {
    if (message.role == "user") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                color = EmeraldContainer,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    } else if (message.report != null) {
        MarketReportCard(
            report = message.report,
            onOpenChart = onOpenChart
        )
    } else {
        Surface(
            color = TerminalCard,
            border = BorderStroke(1.dp, TerminalBorder),
            shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = message.text.ifBlank { "..." },
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
fun MarketReportCard(
    report: MarketReport,
    onOpenChart: () -> Unit
) {
    val biasColor = when (report.marketBias.lowercase()) {
        "bullish" -> EmeraldBright
        "bearish" -> CrimsonBearish
        else -> AmberNeutral
    }
    val biasIcon = when (report.marketBias.lowercase()) {
        "bullish" -> Icons.AutoMirrored.Filled.TrendingUp
        "bearish" -> Icons.AutoMirrored.Filled.TrendingDown
        else -> Icons.Default.HorizontalRule
    }
    val verdictColors = when (report.finalTradeVerdict.uppercase()) {
        "BUY" -> EmeraldContainer to EmeraldBright
        "SELL" -> CrimsonContainer to CrimsonBearish
        else -> AmberContainer to AmberNeutral
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalCard),
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_card_${report.asset}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Asset + Price Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ASSET: ${report.asset} (${report.timeframe})",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldBright
                    )
                    Text(
                        text = MarketStructureEngine.formatPrice(report.currentPrice),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }

                // Final Trade Verdict Pill
                Surface(
                    color = verdictColors.first,
                    border = BorderStroke(1.dp, verdictColors.second.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "VERDICT",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = report.finalTradeVerdict,
                            style = MaterialTheme.typography.labelLarge,
                            color = verdictColors.second,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bias + Indicator Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = biasColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, biasColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = biasIcon,
                            contentDescription = null,
                            tint = biasColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "BIAS: ${report.marketBias.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = biasColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                report.priceChange24hPct?.let { chg ->
                    val chgColor = if (chg >= 0) EmeraldBright else CrimsonBearish
                    Text(
                        text = "24h: ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = chgColor
                    )
                }
            }

            Text(
                text = report.indicatorSnapshot,
                style = MaterialTheme.typography.labelSmall,
                color = CyanVwap
            )

            HorizontalDivider(color = TerminalBorder)

            ReportSectionBlock(
                icon = Icons.Default.Layers,
                title = "ICT ANALYSIS",
                body = report.ictAnalysis
            )
            ReportSectionBlock(
                icon = Icons.Default.WaterDrop,
                title = "LIQUIDITY ANALYSIS",
                body = report.liquidityAnalysis
            )
            ReportSectionBlock(
                icon = Icons.Default.AutoGraph,
                title = "MARKET STRUCTURE",
                body = report.marketStructure
            )
            ReportSectionBlock(
                icon = Icons.Default.Analytics,
                title = "PRICE ACTION",
                body = report.priceAction
            )

            // Potential Trade Setup Box
            Surface(
                color = TerminalSurface,
                border = BorderStroke(1.dp, TerminalBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "POTENTIAL TRADE SETUP",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldBright
                    )
                    SetupKeyValueRow("Entry Zone", report.entryZone)
                    SetupKeyValueRow("Stop Loss", report.stopLoss)
                    SetupKeyValueRow("Target 1", report.target1)
                    SetupKeyValueRow("Target 2", report.target2)
                    SetupKeyValueRow("Risk / Reward", report.riskRewardRatio)
                    SetupKeyValueRow("Invalidation", report.invalidationLevel)
                    Text(
                        text = report.feeAndSlippageNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            // Confidence & Disclaimer
            Surface(
                color = TerminalCardElevated,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = AmberNeutral,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "CONFIDENCE",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberNeutral
                        )
                        Text(
                            text = report.confidence,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Analysis-only. No real trades executed. Past structure does not guarantee profits.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            // Open Annotated Chart CTA
            Button(
                onClick = onOpenChart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_chart_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CandlestickChart,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open Annotated Chart (${report.asset})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ReportSectionBlock(
    icon: ImageVector,
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EmeraldPrimary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldBright
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
    }
}

@Composable
private fun SetupKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(0.38f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            modifier = Modifier.weight(0.62f)
        )
    }
}
