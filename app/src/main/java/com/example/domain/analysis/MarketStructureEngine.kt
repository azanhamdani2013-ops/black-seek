package com.example.domain.analysis

import com.example.data.remote.DeltaOrderBookDto
import com.example.data.remote.LiveMarketBundle
import com.example.domain.model.Candle
import com.example.domain.model.ChartAnnotationSet
import com.example.domain.model.ChartTimeframe
import com.example.domain.model.MarkerAnnotation
import com.example.domain.model.PriceLevelAnnotation
import com.example.domain.model.ZoneAnnotation
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ComputedTradeGeometry(
    val direction: String, // "BUY", "SELL", "NO TRADE"
    val entryPrice: Double?,
    val entryZoneLow: Double?,
    val entryZoneHigh: Double?,
    val stopLoss: Double?,
    val target1: Double?,
    val target2: Double?,
    val invalidation: Double?,
    val grossRiskReward: Double?,
    val netRiskReward: Double?,
    val roundTripCostPct: Double,
    val reason: String
)

data class ComputedMarketSnapshot(
    val symbol: String,
    val timeframe: ChartTimeframe,
    val currentPrice: Double,
    val annotations: ChartAnnotationSet,
    val suggestedBias: String, // Bullish, Bearish, Sideways
    val tradeGeometry: ComputedTradeGeometry,
    val rsi14: Double,
    val ema20: Double,
    val ema50: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHist: Double,
    val atr14: Double,
    val latestVwap: Double,
    val volumeRatio: Double,
    val premiumDiscountZone: String,
    val equilibriumPrice: Double,
    val pdh: Double?,
    val pdl: Double?,
    val sessionLevelsSummary: String,
    val candlestickPatterns: List<String>,
    val orderBookImbalance: String,
    val promptContextSummary: String
)

object MarketStructureEngine {

    fun formatPrice(price: Double): String {
        return when {
            price >= 10000.0 -> DecimalFormat("#,##0.0").format(price)
            price >= 100.0 -> DecimalFormat("#,##0.00").format(price)
            price >= 1.0 -> DecimalFormat("#,##0.000").format(price)
            price >= 0.01 -> DecimalFormat("0.0000").format(price)
            else -> DecimalFormat("0.000000").format(price)
        }
    }

    fun analyzeMarketBundle(
        bundle: LiveMarketBundle,
        timeframe: ChartTimeframe
    ): ComputedMarketSnapshot {
        return analyzeCandles(
            symbol = bundle.product.symbol,
            candles = bundle.candles,
            timeframe = timeframe,
            currentPrice = bundle.currentPrice,
            dailyCandles = bundle.dailyCandles,
            h4Candles = bundle.h4Candles,
            orderBook = bundle.orderBook,
            bestBid = bundle.bestBid,
            bestAsk = bundle.bestAsk,
            takerFeeRate = bundle.takerFeeRate,
            isOriginalAnalysis = true,
            recalculatedNote = null
        )
    }

    fun analyzeCandles(
        symbol: String,
        candles: List<Candle>,
        timeframe: ChartTimeframe,
        currentPrice: Double = candles.lastOrNull()?.close ?: 0.0,
        dailyCandles: List<Candle> = emptyList(),
        h4Candles: List<Candle> = emptyList(),
        orderBook: DeltaOrderBookDto? = null,
        bestBid: Double? = null,
        bestAsk: Double? = null,
        takerFeeRate: Double = 0.0005,
        isOriginalAnalysis: Boolean = true,
        recalculatedNote: String? = null
    ): ComputedMarketSnapshot {
        if (candles.size < 10) {
            return ComputedMarketSnapshot(
                symbol = symbol,
                timeframe = timeframe,
                currentPrice = currentPrice,
                annotations = ChartAnnotationSet(
                    timeframeCode = timeframe.apiCode,
                    isOriginalAnalysis = isOriginalAnalysis,
                    recalculatedNote = recalculatedNote
                ),
                suggestedBias = "Sideways",
                tradeGeometry = ComputedTradeGeometry(
                    direction = "NO TRADE",
                    entryPrice = null,
                    entryZoneLow = null,
                    entryZoneHigh = null,
                    stopLoss = null,
                    target1 = null,
                    target2 = null,
                    invalidation = null,
                    grossRiskReward = null,
                    netRiskReward = null,
                    roundTripCostPct = takerFeeRate * 200.0,
                    reason = "Insufficient candle history (${candles.size} bars)"
                ),
                rsi14 = 50.0,
                ema20 = currentPrice,
                ema50 = currentPrice,
                macdLine = 0.0,
                macdSignal = 0.0,
                macdHist = 0.0,
                atr14 = 0.0,
                latestVwap = currentPrice,
                volumeRatio = 1.0,
                premiumDiscountZone = "Equilibrium",
                equilibriumPrice = currentPrice,
                pdh = null,
                pdl = null,
                sessionLevelsSummary = "Insufficient data",
                candlestickPatterns = emptyList(),
                orderBookImbalance = "Unavailable",
                promptContextSummary = "Insufficient candle data for $symbol on ${timeframe.apiCode}"
            )
        }

        // 1. Technical Indicators
        val closes = candles.map { it.close }
        val atr14 = computeAtr(candles, 14)
        val ema20Series = computeEmaSeries(closes, 20)
        val ema50Series = computeEmaSeries(closes, 50)
        val ema20 = ema20Series.lastOrNull() ?: currentPrice
        val ema50 = ema50Series.lastOrNull() ?: currentPrice
        val rsi14 = computeRsi(closes, 14)
        val (macdLine, macdSignal, macdHist) = computeMacd(closes)
        val vwapSeries = computeVwapSeries(candles)
        val latestVwap = vwapSeries.lastOrNull() ?: currentPrice
        val avgVol = candles.takeLast(20).map { it.volume }.average().coerceAtLeast(1e-9)
        val volumeRatio = candles.last().volume / avgVol

        // 2. Swing Highs & Swing Lows (5-bar fractal: 2 left, 2 right)
        data class SwingPoint(val index: Int, val price: Double, val timeSec: Long, val isHigh: Boolean)

        val swingHighs = mutableListOf<SwingPoint>()
        val swingLows = mutableListOf<SwingPoint>()
        for (i in 2 until candles.size - 2) {
            val c = candles[i]
            val isSwingHigh = c.high >= candles[i - 1].high &&
                c.high > candles[i - 2].high &&
                c.high >= candles[i + 1].high &&
                c.high > candles[i + 2].high
            val isSwingLow = c.low <= candles[i - 1].low &&
                c.low < candles[i - 2].low &&
                c.low <= candles[i + 1].low &&
                c.low < candles[i + 2].low
            if (isSwingHigh) swingHighs.add(SwingPoint(i, c.high, c.timeSec, true))
            if (isSwingLow) swingLows.add(SwingPoint(i, c.low, c.timeSec, false))
        }

        // 3. BSL & SSL Levels (above/below current price)
        val bslLevels = swingHighs
            .filter { it.price > currentPrice }
            .sortedBy { it.price }
            .distinctBy { "%.4f".format(it.price) }
            .take(3)
            .mapIndexed { idx, sw ->
                PriceLevelAnnotation(
                    id = "bsl_$idx",
                    label = if (idx == 0) "BSL (Near) ${formatPrice(sw.price)}" else "BSL ${formatPrice(sw.price)}",
                    price = sw.price,
                    category = "BSL",
                    isConfirmed = true,
                    startIndex = sw.index
                )
            }

        val sslLevels = swingLows
            .filter { it.price < currentPrice }
            .sortedByDescending { it.price }
            .distinctBy { "%.4f".format(it.price) }
            .take(3)
            .mapIndexed { idx, sw ->
                PriceLevelAnnotation(
                    id = "ssl_$idx",
                    label = if (idx == 0) "SSL (Near) ${formatPrice(sw.price)}" else "SSL ${formatPrice(sw.price)}",
                    price = sw.price,
                    category = "SSL",
                    isConfirmed = true,
                    startIndex = sw.index
                )
            }

        // 4. Previous Day High/Low & Session Highs/Lows
        val pdh = if (dailyCandles.size >= 2) dailyCandles[dailyCandles.size - 2].high else null
        val pdl = if (dailyCandles.size >= 2) dailyCandles[dailyCandles.size - 2].low else null
        val sessionLevelsSummary = computeSessionSummary(candles)

        // 5. Liquidity Sweeps (wick pierces prior swing high/low, closes back inside)
        val sweeps = mutableListOf<MarkerAnnotation>()
        val recentWindowStart = max(5, candles.size - 55)
        for (i in recentWindowStart until candles.size) {
            val c = candles[i]
            val priorHigh = swingHighs.lastOrNull { it.index < i - 1 && it.index >= i - 45 }
            if (priorHigh != null && c.high > priorHigh.price && c.close < priorHigh.price) {
                sweeps.add(
                    MarkerAnnotation(
                        id = "sweep_bsl_$i",
                        label = "BSL Sweep",
                        candleIndex = i,
                        timeSec = c.timeSec,
                        price = c.high,
                        isBullish = false,
                        isConfirmed = true
                    )
                )
            }
            val priorLow = swingLows.lastOrNull { it.index < i - 1 && it.index >= i - 45 }
            if (priorLow != null && c.low < priorLow.price && c.close > priorLow.price) {
                sweeps.add(
                    MarkerAnnotation(
                        id = "sweep_ssl_$i",
                        label = "SSL Sweep",
                        candleIndex = i,
                        timeSec = c.timeSec,
                        price = c.low,
                        isBullish = true,
                        isConfirmed = true
                    )
                )
            }
        }
        val finalSweeps = sweeps.takeLast(4)

        // 6. BOS, CHOCH, MSS (structure shifts & breaks with displacement)
        val mssMarkers = mutableListOf<MarkerAnnotation>()
        val bosChochMarkers = mutableListOf<MarkerAnnotation>()
        var runningTrend = if (ema20 >= ema50) 1 else -1 // 1 = bullish, -1 = bearish
        var lastBrokenHighIdx = -1
        var lastBrokenLowIdx = -1

        for (i in max(6, candles.size - 70) until candles.size) {
            val c = candles[i]
            val body = abs(c.close - c.open)
            val isDisplacement = atr14 > 0.0 && body > atr14 * 1.15
            val refHigh = swingHighs.lastOrNull { it.index < i - 1 }
            val refLow = swingLows.lastOrNull { it.index < i - 1 }

            if (refHigh != null && refHigh.index != lastBrokenHighIdx && c.close > refHigh.price) {
                lastBrokenHighIdx = refHigh.index
                if (runningTrend == -1) {
                    runningTrend = 1
                    bosChochMarkers.add(
                        MarkerAnnotation(
                            id = "choch_bull_$i",
                            label = "CHOCH ↑",
                            candleIndex = i,
                            timeSec = c.timeSec,
                            price = refHigh.price,
                            isBullish = true
                        )
                    )
                    if (isDisplacement) {
                        mssMarkers.add(
                            MarkerAnnotation(
                                id = "mss_bull_$i",
                                label = "MSS ↑",
                                candleIndex = i,
                                timeSec = c.timeSec,
                                price = c.high,
                                isBullish = true
                            )
                        )
                    }
                } else {
                    bosChochMarkers.add(
                        MarkerAnnotation(
                            id = "bos_bull_$i",
                            label = "BOS ↑",
                            candleIndex = i,
                            timeSec = c.timeSec,
                            price = refHigh.price,
                            isBullish = true
                        )
                    )
                }
            } else if (refLow != null && refLow.index != lastBrokenLowIdx && c.close < refLow.price) {
                lastBrokenLowIdx = refLow.index
                if (runningTrend == 1) {
                    runningTrend = -1
                    bosChochMarkers.add(
                        MarkerAnnotation(
                            id = "choch_bear_$i",
                            label = "CHOCH ↓",
                            candleIndex = i,
                            timeSec = c.timeSec,
                            price = refLow.price,
                            isBullish = false
                        )
                    )
                    if (isDisplacement) {
                        mssMarkers.add(
                            MarkerAnnotation(
                                id = "mss_bear_$i",
                                label = "MSS ↓",
                                candleIndex = i,
                                timeSec = c.timeSec,
                                price = c.low,
                                isBullish = false
                            )
                        )
                    }
                } else {
                    bosChochMarkers.add(
                        MarkerAnnotation(
                            id = "bos_bear_$i",
                            label = "BOS ↓",
                            candleIndex = i,
                            timeSec = c.timeSec,
                            price = refLow.price,
                            isBullish = false
                        )
                    )
                }
            }
        }

        // 7. Fair Value Gaps (FVG) & Inverse Fair Value Gaps (IFVG)
        val fvgs = mutableListOf<ZoneAnnotation>()
        val ifvgs = mutableListOf<ZoneAnnotation>()
        val fvgScanStart = max(2, candles.size - 80)
        for (i in fvgScanStart until candles.size) {
            val c0 = candles[i - 2]
            val c1 = candles[i - 1]
            val c2 = candles[i]
            val minGap = atr14 * 0.12

            // Bullish FVG: c2.low > c0.high
            if (c2.low > c0.high && (c2.low - c0.high) >= minGap && c1.close > c1.open) {
                val gapTop = c2.low
                val gapBottom = c0.high
                val invertedIndex = (i + 1 until candles.size).firstOrNull { j ->
                    candles[j].close < gapBottom
                }
                if (invertedIndex != null) {
                    ifvgs.add(
                        ZoneAnnotation(
                            id = "ifvg_bear_$i",
                            label = "Bearish IFVG",
                            topPrice = gapTop,
                            bottomPrice = gapBottom,
                            startIndex = i - 1,
                            endIndex = candles.lastIndex,
                            kind = "IFVG_BEAR"
                        )
                    )
                } else {
                    val fullyMitigated = (i + 1 until candles.size).any { j ->
                        candles[j].low <= gapBottom
                    }
                    if (!fullyMitigated) {
                        fvgs.add(
                            ZoneAnnotation(
                                id = "fvg_bull_$i",
                                label = "Bullish FVG",
                                topPrice = gapTop,
                                bottomPrice = gapBottom,
                                startIndex = i - 1,
                                endIndex = candles.lastIndex,
                                kind = "FVG_BULL"
                            )
                        )
                    }
                }
            }

            // Bearish FVG: c2.high < c0.low
            if (c2.high < c0.low && (c0.low - c2.high) >= minGap && c1.close < c1.open) {
                val gapTop = c0.low
                val gapBottom = c2.high
                val invertedIndex = (i + 1 until candles.size).firstOrNull { j ->
                    candles[j].close > gapTop
                }
                if (invertedIndex != null) {
                    ifvgs.add(
                        ZoneAnnotation(
                            id = "ifvg_bull_$i",
                            label = "Bullish IFVG",
                            topPrice = gapTop,
                            bottomPrice = gapBottom,
                            startIndex = i - 1,
                            endIndex = candles.lastIndex,
                            kind = "IFVG_BULL"
                        )
                    )
                } else {
                    val fullyMitigated = (i + 1 until candles.size).any { j ->
                        candles[j].high >= gapTop
                    }
                    if (!fullyMitigated) {
                        fvgs.add(
                            ZoneAnnotation(
                                id = "fvg_bear_$i",
                                label = "Bearish FVG",
                                topPrice = gapTop,
                                bottomPrice = gapBottom,
                                startIndex = i - 1,
                                endIndex = candles.lastIndex,
                                kind = "FVG_BEAR"
                            )
                        )
                    }
                }
            }
        }

        // 8. Order Blocks (last opposing candle before displacement break)
        val orderBlocks = mutableListOf<ZoneAnnotation>()
        for (i in max(3, candles.size - 65) until candles.size - 1) {
            val c = candles[i]
            val next = candles[i + 1]
            val nextBody = abs(next.close - next.open)
            if (atr14 > 0.0 && nextBody > atr14 * 1.25) {
                if (!c.isBullish && next.isBullish && next.close > c.high) {
                    val breached = (i + 2 until candles.size).any { j -> candles[j].close < c.low }
                    if (!breached) {
                        orderBlocks.add(
                            ZoneAnnotation(
                                id = "ob_bull_$i",
                                label = "Bullish OB",
                                topPrice = c.high,
                                bottomPrice = c.low,
                                startIndex = i,
                                endIndex = candles.lastIndex,
                                kind = "OB_BULL"
                            )
                        )
                    }
                } else if (c.isBullish && !next.isBullish && next.close < c.low) {
                    val breached = (i + 2 until candles.size).any { j -> candles[j].close > c.high }
                    if (!breached) {
                        orderBlocks.add(
                            ZoneAnnotation(
                                id = "ob_bear_$i",
                                label = "Bearish OB",
                                topPrice = c.high,
                                bottomPrice = c.low,
                                startIndex = i,
                                endIndex = candles.lastIndex,
                                kind = "OB_BEAR"
                            )
                        )
                    }
                }
            }
        }

        // 9. Support & Resistance (pivot clusters + PDH/PDL)
        val srLevels = mutableListOf<PriceLevelAnnotation>()
        pdh?.let {
            srLevels.add(
                PriceLevelAnnotation(
                    id = "pdh",
                    label = "PDH ${formatPrice(it)}",
                    price = it,
                    category = "RESISTANCE",
                    isConfirmed = true,
                    startIndex = 0
                )
            )
        }
        pdl?.let {
            srLevels.add(
                PriceLevelAnnotation(
                    id = "pdl",
                    label = "PDL ${formatPrice(it)}",
                    price = it,
                    category = "SUPPORT",
                    isConfirmed = true,
                    startIndex = 0
                )
            )
        }
        swingHighs.takeLast(4).maxByOrNull { it.price }?.let { majorRes ->
            srLevels.add(
                PriceLevelAnnotation(
                    id = "res_major",
                    label = "Resistance ${formatPrice(majorRes.price)}",
                    price = majorRes.price,
                    category = "RESISTANCE",
                    isConfirmed = true,
                    startIndex = majorRes.index
                )
            )
        }
        swingLows.takeLast(4).minByOrNull { it.price }?.let { majorSup ->
            srLevels.add(
                PriceLevelAnnotation(
                    id = "sup_major",
                    label = "Support ${formatPrice(majorSup.price)}",
                    price = majorSup.price,
                    category = "SUPPORT",
                    isConfirmed = true,
                    startIndex = majorSup.index
                )
            )
        }

        // 10. Premium & Discount Equilibrium
        val rangeWindow = candles.takeLast(60)
        val rangeHigh = rangeWindow.maxOf { it.high }
        val rangeLow = rangeWindow.minOf { it.low }
        val equilibrium = (rangeHigh + rangeLow) / 2.0
        val premiumDiscountZone = when {
            currentPrice > equilibrium + atr14 * 0.2 -> "Premium (>50%)"
            currentPrice < equilibrium - atr14 * 0.2 -> "Discount (<50%)"
            else -> "Equilibrium (~50%)"
        }

        // 11. Candlestick Patterns & Order Book Imbalance
        val patterns = detectCandlestickPatterns(candles.takeLast(4))
        val obImbalance = computeOrderBookSummary(orderBook, bestBid, bestAsk, currentPrice)

        // 12. Overall Bias & Fee/Slippage-Adjusted Trade Geometry
        val bullScore = listOf(
            runningTrend == 1,
            ema20 > ema50,
            currentPrice > latestVwap,
            macdHist > 0.0,
            finalSweeps.lastOrNull()?.isBullish == true
        ).count { it }

        val bearScore = listOf(
            runningTrend == -1,
            ema20 < ema50,
            currentPrice < latestVwap,
            macdHist < 0.0,
            finalSweeps.lastOrNull()?.isBullish == false
        ).count { it }

        val suggestedBias = when {
            bullScore >= 4 && bearScore <= 1 -> "Bullish"
            bearScore >= 4 && bullScore <= 1 -> "Bearish"
            bullScore > bearScore && runningTrend == 1 -> "Bullish"
            bearScore > bullScore && runningTrend == -1 -> "Bearish"
            else -> "Sideways"
        }

        val spreadPct = if (bestBid != null && bestAsk != null && currentPrice > 0.0) {
            ((bestAsk - bestBid) / currentPrice).coerceAtLeast(0.0)
        } else {
            0.0002
        }
        val roundTripCostRate = (takerFeeRate * 2.0) + spreadPct

        val tradeGeometry = buildTradeGeometry(
            suggestedBias = suggestedBias,
            currentPrice = currentPrice,
            atr14 = atr14,
            bullishZones = (fvgs.filter { it.kind == "FVG_BULL" } + orderBlocks.filter { it.kind == "OB_BULL" }),
            bearishZones = (fvgs.filter { it.kind == "FVG_BEAR" } + orderBlocks.filter { it.kind == "OB_BEAR" }),
            bslLevels = bslLevels,
            sslLevels = sslLevels,
            swingHighs = swingHighs.map { it.price },
            swingLows = swingLows.map { it.price },
            roundTripCostRate = roundTripCostRate
        )

        val tradeLevels = buildList {
            if (tradeGeometry.direction != "NO TRADE" &&
                tradeGeometry.entryPrice != null &&
                tradeGeometry.stopLoss != null &&
                tradeGeometry.target1 != null
            ) {
                add(
                    PriceLevelAnnotation(
                        id = "trade_entry",
                        label = "ENTRY ${formatPrice(tradeGeometry.entryPrice)}",
                        price = tradeGeometry.entryPrice,
                        category = "ENTRY",
                        isConfirmed = false
                    )
                )
                add(
                    PriceLevelAnnotation(
                        id = "trade_sl",
                        label = "SL ${formatPrice(tradeGeometry.stopLoss)}",
                        price = tradeGeometry.stopLoss,
                        category = "SL",
                        isConfirmed = false
                    )
                )
                add(
                    PriceLevelAnnotation(
                        id = "trade_tp1",
                        label = "TP1 ${formatPrice(tradeGeometry.target1)}",
                        price = tradeGeometry.target1,
                        category = "TP1",
                        isConfirmed = false
                    )
                )
                tradeGeometry.target2?.let { tp2 ->
                    add(
                        PriceLevelAnnotation(
                            id = "trade_tp2",
                            label = "TP2 ${formatPrice(tp2)}",
                            price = tp2,
                            category = "TP2",
                            isConfirmed = false
                        )
                    )
                }
            }
        }

        val annotationSet = ChartAnnotationSet(
            timeframeCode = timeframe.apiCode,
            bslLevels = bslLevels,
            sslLevels = sslLevels,
            supportResistanceLevels = srLevels.distinctBy { it.label },
            fairValueGaps = fvgs.takeLast(4),
            inverseFairValueGaps = ifvgs.takeLast(3),
            orderBlocks = orderBlocks.takeLast(4),
            liquiditySweeps = finalSweeps,
            mssMarkers = mssMarkers.takeLast(3),
            bosChochMarkers = bosChochMarkers.takeLast(5),
            vwapSeries = vwapSeries,
            tradeLevels = tradeLevels,
            isOriginalAnalysis = isOriginalAnalysis,
            recalculatedNote = recalculatedNote
        )

        val h4Trend = if (h4Candles.size >= 20) {
            val h4Closes = h4Candles.map { it.close }
            val h4Ema20 = computeEmaSeries(h4Closes, 20).lastOrNull() ?: currentPrice
            if (currentPrice >= h4Ema20) "4H Bullish (above 4H EMA20)" else "4H Bearish (below 4H EMA20)"
        } else "4H Unavailable"

        val promptSummary = buildString {
            appendLine("SYMBOL: $symbol | TIMEFRAME: ${timeframe.apiCode} | LIVE PRICE: ${formatPrice(currentPrice)}")
            appendLine("CANDLES ANALYZED: ${candles.size} real Delta Exchange OHLCV bars")
            appendLine("HTF CONTEXT: $h4Trend | PDH: ${pdh?.let { formatPrice(it) } ?: "N/A"} | PDL: ${pdl?.let { formatPrice(it) } ?: "N/A"}")
            appendLine("SESSIONS (UTC): $sessionLevelsSummary")
            appendLine("PREMIUM/DISCOUNT: $premiumDiscountZone (Range ${formatPrice(rangeLow)} - ${formatPrice(rangeHigh)}, Eq ${formatPrice(equilibrium)})")
            appendLine("INDICATORS: VWAP=${formatPrice(latestVwap)} | EMA20=${formatPrice(ema20)} | EMA50=${formatPrice(ema50)} | RSI(14)=${"%.1f".format(rsi14)} | MACD Hist=${"%.4f".format(macdHist)} | ATR(14)=${formatPrice(atr14)} | VolRatio=${"%.2f".format(volumeRatio)}x")
            appendLine("BSL LEVELS (Confirmed): ${bslLevels.joinToString { formatPrice(it.price) }.ifEmpty { "None nearby" }}")
            appendLine("SSL LEVELS (Confirmed): ${sslLevels.joinToString { formatPrice(it.price) }.ifEmpty { "None nearby" }}")
            appendLine("SWEEPS: ${finalSweeps.joinToString { "${it.label}@${formatPrice(it.price)}" }.ifEmpty { "No recent sweeps" }}")
            appendLine("ACTIVE FVGs: ${annotationSet.fairValueGaps.joinToString { "${it.label}[${formatPrice(it.bottomPrice)}-${formatPrice(it.topPrice)}]" }.ifEmpty { "None unmitigated" }}")
            appendLine("INVERSE FVGs: ${annotationSet.inverseFairValueGaps.joinToString { "${it.label}[${formatPrice(it.bottomPrice)}-${formatPrice(it.topPrice)}]" }.ifEmpty { "None" }}")
            appendLine("ORDER BLOCKS: ${annotationSet.orderBlocks.joinToString { "${it.label}[${formatPrice(it.bottomPrice)}-${formatPrice(it.topPrice)}]" }.ifEmpty { "None unmitigated" }}")
            appendLine("STRUCTURE (BOS/CHOCH/MSS): ${(bosChochMarkers + mssMarkers).takeLast(6).joinToString { "${it.label}@${formatPrice(it.price)}" }.ifEmpty { "Consolidating" }}")
            appendLine("PRICE ACTION PATTERNS: ${patterns.joinToString().ifEmpty { "Neutral candle bodies" }}")
            appendLine("ORDER BOOK: $obImbalance")
            appendLine("COSTS: Est. round-trip taker fee + spread = ${"%.3f".format(roundTripCostRate * 100.0)}%")
            appendLine("COMPUTED SETUP: Verdict=${tradeGeometry.direction}, Reason=${tradeGeometry.reason}, Entry=${tradeGeometry.entryPrice?.let { formatPrice(it) } ?: "N/A"}, SL=${tradeGeometry.stopLoss?.let { formatPrice(it) } ?: "N/A"}, TP1=${tradeGeometry.target1?.let { formatPrice(it) } ?: "N/A"}, TP2=${tradeGeometry.target2?.let { formatPrice(it) } ?: "N/A"}, Net R:R=${tradeGeometry.netRiskReward?.let { "%.2f".format(it) } ?: "N/A"}")
        }

        return ComputedMarketSnapshot(
            symbol = symbol,
            timeframe = timeframe,
            currentPrice = currentPrice,
            annotations = annotationSet,
            suggestedBias = suggestedBias,
            tradeGeometry = tradeGeometry,
            rsi14 = rsi14,
            ema20 = ema20,
            ema50 = ema50,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHist = macdHist,
            atr14 = atr14,
            latestVwap = latestVwap,
            volumeRatio = volumeRatio,
            premiumDiscountZone = premiumDiscountZone,
            equilibriumPrice = equilibrium,
            pdh = pdh,
            pdl = pdl,
            sessionLevelsSummary = sessionLevelsSummary,
            candlestickPatterns = patterns,
            orderBookImbalance = obImbalance,
            promptContextSummary = promptSummary
        )
    }

    private fun buildTradeGeometry(
        suggestedBias: String,
        currentPrice: Double,
        atr14: Double,
        bullishZones: List<ZoneAnnotation>,
        bearishZones: List<ZoneAnnotation>,
        bslLevels: List<PriceLevelAnnotation>,
        sslLevels: List<PriceLevelAnnotation>,
        swingHighs: List<Double>,
        swingLows: List<Double>,
        roundTripCostRate: Double
    ): ComputedTradeGeometry {
        val costPct = roundTripCostRate * 100.0
        if (suggestedBias == "Sideways" || atr14 <= 0.0 || currentPrice <= 0.0) {
            return ComputedTradeGeometry(
                direction = "NO TRADE",
                entryPrice = null,
                entryZoneLow = null,
                entryZoneHigh = null,
                stopLoss = null,
                target1 = null,
                target2 = null,
                invalidation = null,
                grossRiskReward = null,
                netRiskReward = null,
                roundTripCostPct = costPct,
                reason = "Sideways / conflicting structure; no clear ICT displacement setup"
            )
        }

        if (suggestedBias == "Bullish") {
            val zone = bullishZones.filter { it.topPrice <= currentPrice * 1.004 }
                .maxByOrNull { it.topPrice }
            val entryLow = zone?.bottomPrice ?: (currentPrice - atr14 * 0.45)
            val entryHigh = zone?.topPrice ?: currentPrice
            val entry = ((entryLow + entryHigh) / 2.0).coerceAtMost(currentPrice)
            val nearestLow = swingLows.filter { it < entry }.maxOrNull() ?: (entry - atr14 * 1.6)
            val sl = min(nearestLow - atr14 * 0.25, entry - atr14 * 0.9)
            val risk = entry - sl
            if (risk <= 0.0) {
                return ComputedTradeGeometry("NO TRADE", null, null, null, null, null, null, null, null, null, costPct, "Invalid stop distance")
            }
            val tp1 = bslLevels.firstOrNull { it.price > entry + risk * 1.35 }?.price ?: (entry + risk * 1.8)
            val tp2 = bslLevels.getOrNull(1)?.price?.takeIf { it > tp1 } ?: (entry + risk * 2.8)
            val grossRr = (tp1 - entry) / risk
            val costInPrice = entry * roundTripCostRate
            val netRr = ((tp1 - entry) - costInPrice) / (risk + costInPrice)
            if (netRr < 1.35) {
                return ComputedTradeGeometry(
                    direction = "NO TRADE",
                    entryPrice = entry,
                    entryZoneLow = entryLow,
                    entryZoneHigh = entryHigh,
                    stopLoss = sl,
                    target1 = tp1,
                    target2 = tp2,
                    invalidation = sl,
                    grossRiskReward = grossRr,
                    netRiskReward = netRr,
                    roundTripCostPct = costPct,
                    reason = "Net R:R after fees & slippage (${"%.2f".format(netRr)}) below minimum 1.35 threshold"
                )
            }
            return ComputedTradeGeometry(
                direction = "BUY",
                entryPrice = entry,
                entryZoneLow = entryLow,
                entryZoneHigh = entryHigh,
                stopLoss = sl,
                target1 = tp1,
                target2 = tp2,
                invalidation = sl,
                grossRiskReward = grossRr,
                netRiskReward = netRr,
                roundTripCostPct = costPct,
                reason = "Bullish structure aligned with discount/FVG/OB liquidity draw"
            )
        } else {
            val zone = bearishZones.filter { it.bottomPrice >= currentPrice * 0.996 }
                .minByOrNull { it.bottomPrice }
            val entryLow = zone?.bottomPrice ?: currentPrice
            val entryHigh = zone?.topPrice ?: (currentPrice + atr14 * 0.45)
            val entry = ((entryLow + entryHigh) / 2.0).coerceAtLeast(currentPrice)
            val nearestHigh = swingHighs.filter { it > entry }.minOrNull() ?: (entry + atr14 * 1.6)
            val sl = max(nearestHigh + atr14 * 0.25, entry + atr14 * 0.9)
            val risk = sl - entry
            if (risk <= 0.0) {
                return ComputedTradeGeometry("NO TRADE", null, null, null, null, null, null, null, null, null, costPct, "Invalid stop distance")
            }
            val tp1 = sslLevels.firstOrNull { it.price < entry - risk * 1.35 }?.price ?: (entry - risk * 1.8)
            val tp2 = sslLevels.getOrNull(1)?.price?.takeIf { it < tp1 } ?: (entry - risk * 2.8)
            val grossRr = (entry - tp1) / risk
            val costInPrice = entry * roundTripCostRate
            val netRr = ((entry - tp1) - costInPrice) / (risk + costInPrice)
            if (netRr < 1.35) {
                return ComputedTradeGeometry(
                    direction = "NO TRADE",
                    entryPrice = entry,
                    entryZoneLow = entryLow,
                    entryZoneHigh = entryHigh,
                    stopLoss = sl,
                    target1 = tp1,
                    target2 = tp2,
                    invalidation = sl,
                    grossRiskReward = grossRr,
                    netRiskReward = netRr,
                    roundTripCostPct = costPct,
                    reason = "Net R:R after fees & slippage (${"%.2f".format(netRr)}) below minimum 1.35 threshold"
                )
            }
            return ComputedTradeGeometry(
                direction = "SELL",
                entryPrice = entry,
                entryZoneLow = entryLow,
                entryZoneHigh = entryHigh,
                stopLoss = sl,
                target1 = tp1,
                target2 = tp2,
                invalidation = sl,
                grossRiskReward = grossRr,
                netRiskReward = netRr,
                roundTripCostPct = costPct,
                reason = "Bearish structure aligned with premium/FVG/OB liquidity draw"
            )
        }
    }

    private fun computeAtr(candles: List<Candle>, period: Int): Double {
        if (candles.size < 2) return 0.0
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            trs.add(tr)
        }
        return trs.takeLast(period).average()
    }

    private fun computeEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val result = ArrayList<Double>(values.size)
        var ema = values.first()
        result.add(ema)
        for (i in 1 until values.size) {
            ema = (values[i] * k) + (ema * (1.0 - k))
            result.add(ema)
        }
        return result
    }

    private fun computeRsi(closes: List<Double>, period: Int): Double {
        if (closes.size <= period) return 50.0
        var gains = 0.0
        var losses = 0.0
        val start = closes.size - period
        for (i in start until closes.size) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gains += diff else losses -= diff
        }
        val avgGain = gains / period
        val avgLoss = losses / period
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun computeMacd(closes: List<Double>): Triple<Double, Double, Double> {
        if (closes.size < 26) return Triple(0.0, 0.0, 0.0)
        val ema12 = computeEmaSeries(closes, 12)
        val ema26 = computeEmaSeries(closes, 26)
        val macdSeries = closes.indices.map { idx -> ema12[idx] - ema26[idx] }
        val signalSeries = computeEmaSeries(macdSeries, 9)
        val macd = macdSeries.last()
        val signal = signalSeries.last()
        return Triple(macd, signal, macd - signal)
    }

    private fun computeVwapSeries(candles: List<Candle>): List<Double> {
        val result = ArrayList<Double>(candles.size)
        var cumPv = 0.0
        var cumVol = 0.0
        var lastUtcDay = -1
        for (c in candles) {
            val day = ZonedDateTime.ofInstant(Instant.ofEpochSecond(c.timeSec), ZoneOffset.UTC).dayOfYear
            if (day != lastUtcDay) {
                cumPv = 0.0
                cumVol = 0.0
                lastUtcDay = day
            }
            val typical = (c.high + c.low + c.close) / 3.0
            val vol = c.volume.coerceAtLeast(1e-6)
            cumPv += typical * vol
            cumVol += vol
            result.add(cumPv / cumVol)
        }
        return result
    }

    private fun computeSessionSummary(candles: List<Candle>): String {
        val recent = candles.takeLast(96)
        val asia = recent.filter {
            val h = ZonedDateTime.ofInstant(Instant.ofEpochSecond(it.timeSec), ZoneOffset.UTC).hour
            h in 0..5
        }
        val london = recent.filter {
            val h = ZonedDateTime.ofInstant(Instant.ofEpochSecond(it.timeSec), ZoneOffset.UTC).hour
            h in 7..10
        }
        val ny = recent.filter {
            val h = ZonedDateTime.ofInstant(Instant.ofEpochSecond(it.timeSec), ZoneOffset.UTC).hour
            h in 12..16
        }
        val parts = mutableListOf<String>()
        if (asia.isNotEmpty()) parts.add("Asia H:${formatPrice(asia.maxOf { it.high })} L:${formatPrice(asia.minOf { it.low })}")
        if (london.isNotEmpty()) parts.add("London H:${formatPrice(london.maxOf { it.high })} L:${formatPrice(london.minOf { it.low })}")
        if (ny.isNotEmpty()) parts.add("NY H:${formatPrice(ny.maxOf { it.high })} L:${formatPrice(ny.minOf { it.low })}")
        return parts.joinToString(" | ").ifEmpty { "Intraday session levels forming" }
    }

    private fun detectCandlestickPatterns(lastCandles: List<Candle>): List<String> {
        if (lastCandles.size < 2) return emptyList()
        val prev = lastCandles[lastCandles.size - 2]
        val cur = lastCandles.last()
        val body = abs(cur.close - cur.open)
        val range = (cur.high - cur.low).coerceAtLeast(1e-9)
        val upperWick = cur.high - max(cur.open, cur.close)
        val lowerWick = min(cur.open, cur.close) - cur.low
        val patterns = mutableListOf<String>()

        if (lowerWick > body * 2.0 && lowerWick > range * 0.5) {
            patterns.add("Bullish Rejection Pin Bar")
        }
        if (upperWick > body * 2.0 && upperWick > range * 0.5) {
            patterns.add("Bearish Rejection Wick")
        }
        if (cur.isBullish && !prev.isBullish && cur.close > prev.open && cur.open <= prev.close) {
            patterns.add("Bullish Engulfing")
        }
        if (!cur.isBullish && prev.isBullish && cur.close < prev.open && cur.open >= prev.close) {
            patterns.add("Bearish Engulfing")
        }
        if (body / range > 0.72) {
            patterns.add(if (cur.isBullish) "Strong Bullish Momentum Bar" else "Strong Bearish Momentum Bar")
        }
        return patterns
    }

    private fun computeOrderBookSummary(
        orderBook: DeltaOrderBookDto?,
        bestBid: Double?,
        bestAsk: Double?,
        currentPrice: Double
    ): String {
        if (orderBook == null) return "Live ticker active (L2 depth snapshot unavailable)"
        val bidVol = orderBook.buy.take(15).sumOf { it.size ?: 0.0 }
        val askVol = orderBook.sell.take(15).sumOf { it.size ?: 0.0 }
        val total = (bidVol + askVol).coerceAtLeast(1e-9)
        val bidPct = (bidVol / total) * 100.0
        val spreadText = if (bestBid != null && bestAsk != null && currentPrice > 0.0) {
            val bps = ((bestAsk - bestBid) / currentPrice) * 10_000.0
            "Spread=${"%.2f".format(bps)} bps"
        } else "Spread=N/A"
        val skew = when {
            bidPct >= 58.0 -> "Bid-heavy (${"%.0f".format(bidPct)}% bids)"
            bidPct <= 42.0 -> "Ask-heavy (${"%.0f".format(100.0 - bidPct)}% asks)"
            else -> "Balanced (${"%.0f".format(bidPct)}%/${"%.0f".format(100.0 - bidPct)}%)"
        }
        return "$skew | $spreadText"
    }
}
