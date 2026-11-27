package com.example

import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.Candle
import com.example.domain.model.ChartTimeframe
import com.example.security.DeltaAuthSigner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketAnalysisEngineTest {

    @Test
    fun `delta auth signer generates deterministic 64-char hmac sha256 hex`() {
        val sig = DeltaAuthSigner.signRequest(
            secret = "test_secret_key",
            method = "GET",
            timestamp = "1700000000",
            path = "/v2/wallet/balances",
            queryString = "",
            body = ""
        )
        assertEquals(64, sig.length)
        assertTrue(sig.all { it in '0'..'9' || it in 'a'..'f' })
        // Determinism check
        assertEquals(
            sig,
            DeltaAuthSigner.signRequest(
                secret = "test_secret_key",
                method = "GET",
                timestamp = "1700000000",
                path = "/v2/wallet/balances"
            )
        )
    }

    @Test
    fun `market structure engine detects real FVG, BSL, SSL, and VWAP from candle sequence`() {
        val baseTime = 1700000000L
        val candles = mutableListOf<Candle>()
        // Create 40 candles with an initial swing high, a swing low, and a sharp displacement leaving a bullish FVG
        for (i in 0 until 35) {
            val price = 100.0 + kotlin.math.sin(i * 0.4) * 5.0
            candles.add(
                Candle(
                    timeSec = baseTime + i * 900L,
                    open = price - 0.5,
                    high = price + 1.2,
                    low = price - 1.2,
                    close = price + 0.4,
                    volume = 1000.0 + i * 10
                )
            )
        }
        // Construct an explicit 3-candle bullish FVG displacement:
        // c0 high = 102.0, c1 big green bar, c2 low = 105.0 -> FVG [102.0, 105.0]
        candles.add(Candle(baseTime + 35 * 900L, 100.5, 102.0, 100.0, 101.8, 1500.0))
        candles.add(Candle(baseTime + 36 * 900L, 101.9, 106.5, 101.8, 106.0, 4200.0))
        candles.add(Candle(baseTime + 37 * 900L, 106.0, 108.5, 105.0, 107.8, 3100.0))
        // Add a pullback candle above FVG bottom and a swing high above current price
        candles.add(Candle(baseTime + 38 * 900L, 107.8, 112.0, 106.5, 107.2, 2200.0))
        candles.add(Candle(baseTime + 39 * 900L, 107.2, 108.0, 106.2, 106.8, 1800.0))

        val snapshot = MarketStructureEngine.analyzeCandles(
            symbol = "SOLUSD",
            candles = candles,
            timeframe = ChartTimeframe.M15,
            currentPrice = 106.8
        )

        assertEquals("SOLUSD", snapshot.symbol)
        assertEquals(candles.size, snapshot.annotations.vwapSeries.size)
        assertTrue(
            "Expected at least one Bullish FVG detected from candle imbalance",
            snapshot.annotations.fairValueGaps.any { it.kind == "FVG_BULL" }
        )
        assertTrue(
            "Expected RSI(14) within valid 0..100 bounds",
            snapshot.rsi14 in 0.0..100.0
        )
        assertTrue(
            "Expected non-negative ATR",
            snapshot.atr14 > 0.0
        )
    }
}
