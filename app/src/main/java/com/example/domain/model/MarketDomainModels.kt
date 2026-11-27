package com.example.domain.model

import com.squareup.moshi.JsonClass

enum class ChartTimeframe(
    val apiCode: String,
    val displayLabel: String,
    val durationSeconds: Long,
    val lookbackCandles: Int
) {
    M1("1m", "1m", 60L, 180),
    M3("3m", "3m", 180L, 180),
    M5("5m", "5m", 300L, 180),
    M15("15m", "15m", 900L, 180),
    M30("30m", "30m", 1800L, 180),
    H1("1h", "1h", 3600L, 180),
    H4("4h", "4h", 14400L, 160),
    D1("1d", "1D", 86400L, 120);

    companion object {
        fun fromCode(code: String): ChartTimeframe {
            return entries.firstOrNull { it.apiCode.equals(code, ignoreCase = true) } ?: M15
        }
    }
}

@JsonClass(generateAdapter = true)
data class Candle(
    val timeSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
) {
    val isBullish: Boolean get() = close >= open
}

@JsonClass(generateAdapter = true)
data class PriceLevelAnnotation(
    val id: String,
    val label: String,
    val price: Double,
    val category: String, // BSL, SSL, SUPPORT, RESISTANCE, PDH, PDL, SESSION_HIGH, SESSION_LOW, ENTRY, SL, TP1, TP2
    val isConfirmed: Boolean = true,
    val startIndex: Int = 0
)

@JsonClass(generateAdapter = true)
data class ZoneAnnotation(
    val id: String,
    val label: String,
    val topPrice: Double,
    val bottomPrice: Double,
    val startIndex: Int,
    val endIndex: Int,
    val kind: String, // FVG_BULL, FVG_BEAR, IFVG_BULL, IFVG_BEAR, OB_BULL, OB_BEAR, BREAKER_BULL, BREAKER_BEAR
    val isConfirmed: Boolean = true
)

@JsonClass(generateAdapter = true)
data class MarkerAnnotation(
    val id: String,
    val label: String, // SWEEP_BSL, SWEEP_SSL, MSS_BULL, MSS_BEAR, BOS_BULL, BOS_BEAR, CHOCH_BULL, CHOCH_BEAR
    val candleIndex: Int,
    val timeSec: Long,
    val price: Double,
    val isBullish: Boolean,
    val isConfirmed: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ChartAnnotationSet(
    val timeframeCode: String,
    val bslLevels: List<PriceLevelAnnotation> = emptyList(),
    val sslLevels: List<PriceLevelAnnotation> = emptyList(),
    val supportResistanceLevels: List<PriceLevelAnnotation> = emptyList(),
    val fairValueGaps: List<ZoneAnnotation> = emptyList(),
    val inverseFairValueGaps: List<ZoneAnnotation> = emptyList(),
    val orderBlocks: List<ZoneAnnotation> = emptyList(),
    val liquiditySweeps: List<MarkerAnnotation> = emptyList(),
    val mssMarkers: List<MarkerAnnotation> = emptyList(),
    val bosChochMarkers: List<MarkerAnnotation> = emptyList(),
    val vwapSeries: List<Double> = emptyList(),
    val tradeLevels: List<PriceLevelAnnotation> = emptyList(),
    val isOriginalAnalysis: Boolean = true,
    val recalculatedNote: String? = null
)

enum class AnnotationLayer(val label: String) {
    BSL("BSL"),
    SSL("SSL"),
    FVG("FVG"),
    IFVG("IFVG"),
    ORDER_BLOCKS("Order Blocks"),
    SWEEPS("Sweeps"),
    MSS("MSS"),
    BOS_CHOCH("BOS / CHOCH"),
    SUPPORT_RESISTANCE("S / R"),
    VWAP("VWAP"),
    TRADE_SETUP("Entry / SL / TP")
}

@JsonClass(generateAdapter = true)
data class MarketReport(
    val asset: String,
    val timeframe: String,
    val currentPrice: Double,
    val priceChange24hPct: Double?,
    val marketBias: String, // Bullish, Bearish, Sideways
    val ictAnalysis: String,
    val liquidityAnalysis: String,
    val marketStructure: String,
    val priceAction: String,
    val finalTradeVerdict: String, // BUY, SELL, NO TRADE
    val entryZone: String,
    val stopLoss: String,
    val target1: String,
    val target2: String,
    val riskRewardRatio: String,
    val invalidationLevel: String,
    val feeAndSlippageNote: String,
    val confidence: String,
    val indicatorSnapshot: String,
    val timestampEpochMs: Long
)

@JsonClass(generateAdapter = true)
data class ChatMessageItem(
    val id: String,
    val role: String, // "user", "assistant", "system"
    val text: String,
    val report: MarketReport? = null,
    val analysisId: String? = null,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class SavedAnalysis(
    val id: String,
    val symbol: String,
    val timeframeCode: String,
    val currentPrice: Double,
    val marketBias: String,
    val verdict: String,
    val createdAtEpochMs: Long,
    val report: MarketReport,
    val candles: List<Candle>,
    val annotations: ChartAnnotationSet,
    val chatMessages: List<ChatMessageItem>
)
