package com.example.data.ai

import android.util.Log
import com.example.data.remote.LiveMarketBundle
import com.example.domain.analysis.ComputedMarketSnapshot
import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.MarketReport
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiMarketAnalyst"

class GeminiMarketAnalyst {

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "marketBias" to Schema.enumeration(
                values = listOf("Bullish", "Bearish", "Sideways"),
                description = "Overall directional bias grounded in market structure and liquidity"
            ),
            "ictAnalysis" to Schema.string(
                description = "Detailed ICT analysis covering liquidity sweeps, FVG, IFVG, Order Blocks, Breaker Blocks, MSS, CISD, Premium/Discount, PDH/PDL, and sessions using only verified levels."
            ),
            "liquidityAnalysis" to Schema.string(
                description = "BSL levels, SSL levels, and liquidity sweep status marked as [CONFIRMED] or [ESTIMATED]."
            ),
            "marketStructure" to Schema.string(
                description = "Current structure, trend direction, BOS/CHOCH/MSS events, and key swing highs and lows."
            ),
            "priceAction" to Schema.string(
                description = "Candlestick patterns, rejection wicks, momentum, support/resistance, and confirming indicator telemetry (VWAP, RSI, MACD, EMA, ATR, Volume)."
            ),
            "finalTradeVerdict" to Schema.enumeration(
                values = listOf("BUY", "SELL", "NO TRADE"),
                description = "Final verdict. Choose NO TRADE if confluence is weak or net R:R after fees/slippage is unfavorable."
            ),
            "entryZone" to Schema.string(
                description = "Projected [ESTIMATED] entry zone price range or N/A if NO TRADE"
            ),
            "stopLoss" to Schema.string(
                description = "Projected [ESTIMATED] stop loss price or N/A if NO TRADE"
            ),
            "target1" to Schema.string(
                description = "Projected [ESTIMATED] Target 1 price or N/A if NO TRADE"
            ),
            "target2" to Schema.string(
                description = "Projected [ESTIMATED] Target 2 price or N/A if NO TRADE"
            ),
            "riskRewardRatio" to Schema.string(
                description = "Net risk/reward ratio accounting for Delta Exchange taker fees and spread/slippage, or N/A"
            ),
            "invalidationLevel" to Schema.string(
                description = "Price level that invalidates the thesis"
            ),
            "confidence" to Schema.string(
                description = "Evidence-based confidence assessment (Low/Moderate/High) clearly noting uncertainties, risks, and analysis-only disclaimer."
            )
        )
    )

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
                responseSchema = reportSchema
            },
            systemInstruction = content {
                text(
                    """
                    You are BLACK SEEKER AI, an institutional quantitative market analyst specializing in ICT (Inner Circle Trader), Smart Money Concepts (SMC), liquidity engineering, and price action on Delta Exchange.
                    STRICT RULES:
                    1. NEVER invent prices, liquidity levels, FVGs, or order blocks. Use ONLY the verified live market data and computed candle metrics provided in the prompt.
                    2. Prioritize liquidity sweeps, market structure (MSS/BOS/CHOCH/CISD), displacement, and order flow over lagging indicators alone.
                    3. Clearly label observed historical levels as [CONFIRMED] and forward trade zones as [ESTIMATED].
                    4. If structure is choppy, conflicting, or net R:R after Delta Exchange fees and bid-ask slippage is unfavorable, output finalTradeVerdict = "NO TRADE".
                    5. Never promise profits. This tool is analysis-only with zero real trade execution.
                    """.trimIndent()
                )
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.3f
            },
            systemInstruction = content {
                text(
                    """
                    You are BLACK SEEKER AI answering follow-up questions about a specific live Delta Exchange market analysis.
                    Stay strictly grounded in the provided verified market telemetry, candle structure, and computed levels.
                    Never fabricate prices or levels. Clearly distinguish [CONFIRMED] vs [ESTIMATED] levels.
                    Keep answers concise, crisp, institutional, and analysis-only (never promise profits).
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun generateStructuredReport(
        bundle: LiveMarketBundle,
        snapshot: ComputedMarketSnapshot,
        userQuery: String
    ): MarketReport {
        val prompt = buildString {
            appendLine("User Request: $userQuery")
            appendLine("Product: ${bundle.product.symbol} (${bundle.product.contractType ?: "perpetual"})")
            appendLine("24h Change %: ${bundle.ticker.markChange24h?.let { "%.2f%%".format(it) } ?: "N/A"}")
            appendLine("Funding Rate: ${bundle.ticker.fundingRate?.let { "%.5f%%".format(it * 100.0) } ?: "N/A"}")
            appendLine("Open Interest: ${bundle.ticker.oi?.let { MarketStructureEngine.formatPrice(it) } ?: "N/A"}")
            appendLine()
            appendLine("=== VERIFIED DELTA EXCHANGE TELEMETRY & COMPUTED ICT/SMC DATA ===")
            appendLine(snapshot.promptContextSummary)
            appendLine()
            appendLine("Produce the institutional analysis JSON strictly grounded in these verified figures.")
        }

        return try {
            val response = withTimeout(60_000L) {
                structuredModel.generateContent(prompt)
            }
            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini returned an empty analysis response.")

            val json = JSONObject(rawJson)
            val geom = snapshot.tradeGeometry
            val aiVerdict = json.optString("finalTradeVerdict", geom.direction)
            val aiBias = json.optString("marketBias", snapshot.suggestedBias)

            // Keep setup prices grounded in actual computed trade geometry if AI agrees on direction
            val isNoTrade = aiVerdict.equals("NO TRADE", ignoreCase = true) || geom.direction == "NO TRADE"
            val effectiveVerdict = if (isNoTrade) "NO TRADE" else aiVerdict

            val entryStr = if (effectiveVerdict == "NO TRADE") {
                "N/A — No high-probability setup (${geom.reason})"
            } else {
                json.optString("entryZone").takeIf { it.isNotBlank() }
                    ?: "[ESTIMATED] ${geom.entryZoneLow?.let { MarketStructureEngine.formatPrice(it) }} – ${geom.entryZoneHigh?.let { MarketStructureEngine.formatPrice(it) }}"
            }

            val slStr = if (effectiveVerdict == "NO TRADE") "N/A" else {
                json.optString("stopLoss").takeIf { it.isNotBlank() }
                    ?: geom.stopLoss?.let { "[ESTIMATED] ${MarketStructureEngine.formatPrice(it)}" } ?: "N/A"
            }

            val tp1Str = if (effectiveVerdict == "NO TRADE") "N/A" else {
                json.optString("target1").takeIf { it.isNotBlank() }
                    ?: geom.target1?.let { "[ESTIMATED] ${MarketStructureEngine.formatPrice(it)}" } ?: "N/A"
            }

            val tp2Str = if (effectiveVerdict == "NO TRADE") "N/A" else {
                json.optString("target2").takeIf { it.isNotBlank() }
                    ?: geom.target2?.let { "[ESTIMATED] ${MarketStructureEngine.formatPrice(it)}" } ?: "N/A"
            }

            val rrStr = if (effectiveVerdict == "NO TRADE") {
                geom.netRiskReward?.let { "Net ${"%.2f".format(it)}R (below threshold)" } ?: "N/A"
            } else {
                json.optString("riskRewardRatio").takeIf { it.isNotBlank() }
                    ?: geom.netRiskReward?.let { "Net ${"%.2f".format(it)}:1 (after fees & slippage)" } ?: "N/A"
            }

            val feeNote = "Taker fee: ${"%.3f".format(bundle.takerFeeRate * 100)}% per side • Est. round-trip fee + spread: ${"%.3f".format(geom.roundTripCostPct)}%"

            val indicatorSnapshot = buildString {
                append("VWAP ${MarketStructureEngine.formatPrice(snapshot.latestVwap)}")
                append(" • RSI(14) ${"%.1f".format(snapshot.rsi14)}")
                append(" • EMA20/50 ${MarketStructureEngine.formatPrice(snapshot.ema20)}/${MarketStructureEngine.formatPrice(snapshot.ema50)}")
                append(" • ATR ${MarketStructureEngine.formatPrice(snapshot.atr14)}")
                append(" • Vol ${"%.2f".format(snapshot.volumeRatio)}x")
            }

            MarketReport(
                asset = snapshot.symbol,
                timeframe = snapshot.timeframe.apiCode,
                currentPrice = snapshot.currentPrice,
                priceChange24hPct = bundle.ticker.markChange24h,
                marketBias = aiBias,
                ictAnalysis = json.optString("ictAnalysis", "ICT structure computed from live Delta Exchange candles."),
                liquidityAnalysis = json.optString("liquidityAnalysis", "BSL/SSL levels mapped from verified swing points."),
                marketStructure = json.optString("marketStructure", "Market structure evaluated via BOS/CHOCH/MSS."),
                priceAction = json.optString("priceAction", "Price action evaluated with VWAP, RSI, MACD, EMA, ATR & Volume."),
                finalTradeVerdict = effectiveVerdict,
                entryZone = entryStr,
                stopLoss = slStr,
                target1 = tp1Str,
                target2 = tp2Str,
                riskRewardRatio = rrStr,
                invalidationLevel = json.optString("invalidationLevel").ifBlank {
                    geom.invalidation?.let { MarketStructureEngine.formatPrice(it) } ?: "Break of key structural swing"
                },
                feeAndSlippageNote = feeNote,
                confidence = json.optString("confidence", "Moderate — Subject to real-time order book liquidity and volatility. Analysis only."),
                indicatorSnapshot = indicatorSnapshot,
                timestampEpochMs = System.currentTimeMillis()
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini structured analysis timed out", e)
            throw IllegalStateException("Gemini AI analysis timed out after 60 seconds. Please retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini structured analysis failed", e)
            throw IllegalStateException(
                "Gemini AI analysis failed: ${e.localizedMessage ?: "Check Firebase App Check & network."}",
                e
            )
        }
    }

    fun streamFollowUp(
        snapshotSummary: String,
        priorReport: MarketReport,
        history: List<ChatMessageItem>,
        question: String
    ): Flow<String> = flow {
        val contextSeed = buildString {
            appendLine("ACTIVE ANALYSIS CONTEXT FOR ${priorReport.asset} (${priorReport.timeframe}):")
            appendLine("Live Price at Analysis: ${MarketStructureEngine.formatPrice(priorReport.currentPrice)}")
            appendLine("Bias: ${priorReport.marketBias} | Verdict: ${priorReport.finalTradeVerdict}")
            appendLine("Entry: ${priorReport.entryZone} | SL: ${priorReport.stopLoss} | TP1: ${priorReport.target1} | TP2: ${priorReport.target2}")
            appendLine("Indicators: ${priorReport.indicatorSnapshot}")
            appendLine("Verified Computed Data:")
            appendLine(snapshotSummary)
        }

        val chatHistory = mutableListOf<Content>(
            content("user") { text("Here is the verified market data context for this session:\n$contextSeed") },
            content("model") {
                text(
                    "Understood. I have the verified Delta Exchange telemetry and ICT/SMC structure for ${priorReport.asset}. Ask any follow-up question."
                )
            }
        )

        history.takeLast(8).forEach { msg ->
            if (msg.role == "user") {
                chatHistory.add(content("user") { text(msg.text) })
            } else if (msg.role == "assistant" && msg.text.isNotBlank()) {
                chatHistory.add(content("model") { text(msg.text) })
            }
        }

        try {
            val chat = chatModel.startChat(history = chatHistory)
            val sb = StringBuilder()
            withTimeout(60_000L) {
                chat.sendMessageStream(question).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        sb.append(piece)
                        emit(sb.toString())
                    }
                }
            }
            if (sb.isBlank()) {
                throw IllegalStateException("Gemini returned an empty follow-up response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini follow-up stream timed out", e)
            throw IllegalStateException("Follow-up response timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini follow-up stream failed", e)
            throw e
        }
    }
}
