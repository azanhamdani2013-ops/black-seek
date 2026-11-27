package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.AnnotationLayer
import com.example.domain.model.Candle
import com.example.domain.model.ChartAnnotationSet
import com.example.ui.theme.AmberNeutral
import com.example.ui.theme.BlueStructure
import com.example.ui.theme.CrimsonBearish
import com.example.ui.theme.CyanVwap
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldOrderBlock
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PurpleIfvg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun InteractiveCandlestickChart(
    candles: List<Candle>,
    annotations: ChartAnnotationSet?,
    enabledLayers: Set<AnnotationLayer>,
    modifier: Modifier = Modifier
) {
    if (candles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No candle data loaded",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        return
    }

    var candleWidthPx by remember { mutableFloatStateOf(18f) }
    var scrollOffsetPx by remember { mutableFloatStateOf(0f) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    // Reset scroll to the latest candles when dataset changes
    LaunchedEffect(candles.size, candles.lastOrNull()?.timeSec) {
        scrollOffsetPx = 0f
        selectedIndex = candles.lastIndex
    }

    val timeFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("candlestick_chart_canvas")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(candles.size) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val prevWidth = candleWidthPx
                        val nextWidth = (prevWidth * zoom).coerceIn(7f, 52f)
                        candleWidthPx = nextWidth
                        val totalContentWidth = candles.size * nextWidth
                        val plotWidth = (size.width - 150f).coerceAtLeast(100f)
                        val maxScroll = (totalContentWidth - plotWidth).coerceAtLeast(0f)
                        // pan.x > 0 drags right (moves backward in history -> increases scrollOffset)
                        scrollOffsetPx = (scrollOffsetPx + pan.x).coerceIn(0f, maxScroll)
                    }
                }
                .pointerInput(candles.size, candleWidthPx, scrollOffsetPx) {
                    detectTapGestures { offset ->
                        val plotWidth = (size.width - 150f).coerceAtLeast(100f)
                        if (offset.x <= plotWidth) {
                            val totalContentWidth = candles.size * candleWidthPx
                            val maxScroll = (totalContentWidth - plotWidth).coerceAtLeast(0f)
                            val clampedScroll = scrollOffsetPx.coerceIn(0f, maxScroll)
                            val rightMostX = plotWidth + clampedScroll
                            val idxFromEnd = ((rightMostX - offset.x) / candleWidthPx).toInt()
                            val idx = (candles.lastIndex - idxFromEnd).coerceIn(0, candles.lastIndex)
                            selectedIndex = idx
                        }
                    }
                }
        ) {
            val rightAxisWidth = 148f
            val bottomAxisHeight = 44f
            val topPadding = 24f
            val plotWidth = (size.width - rightAxisWidth).coerceAtLeast(80f)
            val plotHeight = (size.height - bottomAxisHeight - topPadding).coerceAtLeast(80f)

            val totalContentWidth = candles.size * candleWidthPx
            val maxScroll = (totalContentWidth - plotWidth).coerceAtLeast(0f)
            val effectiveScroll = scrollOffsetPx.coerceIn(0f, maxScroll)

            // Visible candle index window
            val visibleCount = (plotWidth / candleWidthPx).toInt() + 2
            val rightIndex = (candles.lastIndex - (effectiveScroll / candleWidthPx).toInt())
                .coerceIn(0, candles.lastIndex)
            val leftIndex = (rightIndex - visibleCount).coerceIn(0, rightIndex)

            fun indexToX(idx: Int): Float {
                val distFromEnd = candles.lastIndex - idx
                return plotWidth - (distFromEnd * candleWidthPx) + effectiveScroll - (candleWidthPx * 0.5f)
            }

            // Compute Y-range across visible candles + nearby active setup levels
            var minPrice = Double.MAX_VALUE
            var maxPrice = Double.MIN_VALUE
            for (i in leftIndex..rightIndex) {
                minPrice = min(minPrice, candles[i].low)
                maxPrice = max(maxPrice, candles[i].high)
            }

            if (annotations != null && AnnotationLayer.TRADE_SETUP in enabledLayers) {
                annotations.tradeLevels.forEach { lvl ->
                    if (lvl.price in (minPrice * 0.85)..(maxPrice * 1.15)) {
                        minPrice = min(minPrice, lvl.price)
                        maxPrice = max(maxPrice, lvl.price)
                    }
                }
            }

            val rawSpan = (maxPrice - minPrice).coerceAtLeast(maxPrice * 0.002)
            val paddedMin = minPrice - rawSpan * 0.10
            val paddedMax = maxPrice + rawSpan * 0.10
            val span = (paddedMax - paddedMin).coerceAtLeast(1e-8)

            fun priceToY(price: Double): Float {
                val ratio = ((price - paddedMin) / span).toFloat()
                return topPadding + plotHeight - (ratio * plotHeight)
            }

            // 1. Background Grid & Price Axis Labels
            val textPaint = Paint().apply {
                isAntiAlias = true
                color = TextMuted.toArgb()
                textSize = 24f
                typeface = Typeface.MONOSPACE
            }
            val gridLines = 5
            for (g in 0..gridLines) {
                val frac = g.toFloat() / gridLines
                val y = topPadding + frac * plotHeight
                val priceAtLine = paddedMax - frac * span
                drawLine(
                    color = TerminalGridLine,
                    start = Offset(0f, y),
                    end = Offset(plotWidth, y),
                    strokeWidth = 1f
                )
                drawContext.canvas.nativeCanvas.drawText(
                    MarketStructureEngine.formatPrice(priceAtLine),
                    plotWidth + 10f,
                    y + 8f,
                    textPaint
                )
            }

            // Vertical axis divider
            drawLine(
                color = TerminalBorder,
                start = Offset(plotWidth, 0f),
                end = Offset(plotWidth, plotHeight + topPadding),
                strokeWidth = 1.5f
            )
            drawLine(
                color = TerminalBorder,
                start = Offset(0f, topPadding + plotHeight),
                end = Offset(size.width, topPadding + plotHeight),
                strokeWidth = 1.5f
            )

            // Helper for horizontal level lines + right badge
            fun drawHorizontalAnnotation(
                price: Double,
                label: String,
                color: Color,
                dashed: Boolean = true,
                strokeWidth: Float = 2f,
                startIndex: Int = 0
            ) {
                if (price < paddedMin || price > paddedMax) return
                val y = priceToY(price)
                val xStart = max(0f, indexToX(startIndex.coerceIn(0, candles.lastIndex)))
                val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null
                drawLine(
                    color = color,
                    start = Offset(xStart, y),
                    end = Offset(plotWidth, y),
                    strokeWidth = strokeWidth,
                    pathEffect = effect
                )
                // Tag pill on right price axis
                val pillTop = y - 14f
                drawRect(
                    color = color.copy(alpha = 0.22f),
                    topLeft = Offset(plotWidth + 2f, pillTop),
                    size = Size(rightAxisWidth - 4f, 28f)
                )
                val badgePaint = Paint().apply {
                    isAntiAlias = true
                    this.color = color.toArgb()
                    textSize = 21f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(
                    label.take(12),
                    plotWidth + 8f,
                    y + 7f,
                    badgePaint
                )
            }

            // Helper for rectangular zones (FVG, IFVG, Order Blocks)
            fun drawZoneRect(
                topPrice: Double,
                bottomPrice: Double,
                startIdx: Int,
                endIdx: Int,
                fillColor: Color,
                borderColor: Color,
                tag: String,
                dashedBorder: Boolean = false
            ) {
                if (topPrice < paddedMin || bottomPrice > paddedMax) return
                val yTop = priceToY(min(topPrice, paddedMax))
                val yBottom = priceToY(max(bottomPrice, paddedMin))
                val height = (yBottom - yTop).coerceAtLeast(3f)
                val xStart = indexToX(startIdx.coerceIn(0, candles.lastIndex)).coerceIn(0f, plotWidth)
                val xEnd = (indexToX(endIdx.coerceIn(0, candles.lastIndex)) + candleWidthPx * 0.5f)
                    .coerceIn(xStart, plotWidth)
                val w = (xEnd - xStart).coerceAtLeast(6f)

                drawRect(
                    color = fillColor,
                    topLeft = Offset(xStart, yTop),
                    size = Size(w, height)
                )
                drawRect(
                    color = borderColor,
                    topLeft = Offset(xStart, yTop),
                    size = Size(w, height),
                    style = Stroke(
                        width = 1.5f,
                        pathEffect = if (dashedBorder) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
                    )
                )
                val tagPaint = Paint().apply {
                    isAntiAlias = true
                    color = borderColor.toArgb()
                    textSize = 20f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(
                    tag,
                    xStart + 6f,
                    yTop + 20f,
                    tagPaint
                )
            }

            // 2. Render Zones UNDER candles (Order Blocks, FVG, IFVG)
            if (annotations != null) {
                if (AnnotationLayer.ORDER_BLOCKS in enabledLayers) {
                    annotations.orderBlocks.forEach { ob ->
                        val isBull = ob.kind.contains("BULL")
                        val c = if (isBull) GoldOrderBlock else CrimsonBearish
                        drawZoneRect(
                            topPrice = ob.topPrice,
                            bottomPrice = ob.bottomPrice,
                            startIdx = ob.startIndex,
                            endIdx = ob.endIndex,
                            fillColor = c.copy(alpha = 0.14f),
                            borderColor = c.copy(alpha = 0.7f),
                            tag = if (isBull) "OB+" else "OB-"
                        )
                    }
                }
                if (AnnotationLayer.FVG in enabledLayers) {
                    annotations.fairValueGaps.forEach { fvg ->
                        val isBull = fvg.kind.contains("BULL")
                        val c = if (isBull) EmeraldPrimary else CrimsonBearish
                        drawZoneRect(
                            topPrice = fvg.topPrice,
                            bottomPrice = fvg.bottomPrice,
                            startIdx = fvg.startIndex,
                            endIdx = fvg.endIndex,
                            fillColor = c.copy(alpha = 0.16f),
                            borderColor = c.copy(alpha = 0.75f),
                            tag = if (isBull) "FVG+" else "FVG-"
                        )
                    }
                }
                if (AnnotationLayer.IFVG in enabledLayers) {
                    annotations.inverseFairValueGaps.forEach { ifvg ->
                        drawZoneRect(
                            topPrice = ifvg.topPrice,
                            bottomPrice = ifvg.bottomPrice,
                            startIdx = ifvg.startIndex,
                            endIdx = ifvg.endIndex,
                            fillColor = PurpleIfvg.copy(alpha = 0.18f),
                            borderColor = PurpleIfvg.copy(alpha = 0.85f),
                            tag = "IFVG",
                            dashedBorder = true
                        )
                    }
                }
            }

            // 3. Horizontal Levels (Support/Resistance, BSL, SSL)
            if (annotations != null) {
                if (AnnotationLayer.SUPPORT_RESISTANCE in enabledLayers) {
                    annotations.supportResistanceLevels.forEach { lvl ->
                        drawHorizontalAnnotation(
                            price = lvl.price,
                            label = lvl.label.substringBefore(" "),
                            color = TextSecondary.copy(alpha = 0.75f),
                            dashed = true,
                            strokeWidth = 1.5f,
                            startIndex = lvl.startIndex
                        )
                    }
                }
                if (AnnotationLayer.BSL in enabledLayers) {
                    annotations.bslLevels.forEach { bsl ->
                        drawHorizontalAnnotation(
                            price = bsl.price,
                            label = "BSL ${MarketStructureEngine.formatPrice(bsl.price)}",
                            color = EmeraldBright,
                            dashed = true,
                            strokeWidth = 2f,
                            startIndex = bsl.startIndex
                        )
                    }
                }
                if (AnnotationLayer.SSL in enabledLayers) {
                    annotations.sslLevels.forEach { ssl ->
                        drawHorizontalAnnotation(
                            price = ssl.price,
                            label = "SSL ${MarketStructureEngine.formatPrice(ssl.price)}",
                            color = CrimsonBearish,
                            dashed = true,
                            strokeWidth = 2f,
                            startIndex = ssl.startIndex
                        )
                    }
                }
            }

            // 4. Candlesticks
            val bodyWidth = (candleWidthPx * 0.68f).coerceAtLeast(2f)
            for (i in leftIndex..rightIndex) {
                val c = candles[i]
                val cx = indexToX(i)
                if (cx < -candleWidthPx || cx > plotWidth + candleWidthPx) continue

                val candleColor = if (c.isBullish) EmeraldPrimary else CrimsonBearish
                val yHigh = priceToY(c.high)
                val yLow = priceToY(c.low)
                val yOpen = priceToY(c.open)
                val yClose = priceToY(c.close)

                // Wick
                drawLine(
                    color = candleColor,
                    start = Offset(cx, yHigh),
                    end = Offset(cx, yLow),
                    strokeWidth = max(1.5f, candleWidthPx * 0.1f)
                )

                // Body
                val bodyTop = min(yOpen, yClose)
                val bodyBottom = max(yOpen, yClose)
                val bodyH = (bodyBottom - bodyTop).coerceAtLeast(2f)
                drawRect(
                    color = candleColor,
                    topLeft = Offset(cx - bodyWidth * 0.5f, bodyTop),
                    size = Size(bodyWidth, bodyH)
                )

                // Time ticks every ~6 candles
                if (i % max(6, visibleCount / 4) == 0 && cx in 20f..(plotWidth - 60f)) {
                    val label = timeFormat.format(Date(c.timeSec * 1000L))
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        cx - 42f,
                        topPadding + plotHeight + 28f,
                        textPaint
                    )
                }
            }

            // 5. VWAP Curve
            if (annotations != null && AnnotationLayer.VWAP in enabledLayers && annotations.vwapSeries.size == candles.size) {
                val vwapPath = Path()
                var started = false
                for (i in leftIndex..rightIndex) {
                    val v = annotations.vwapSeries[i]
                    if (v in paddedMin..paddedMax) {
                        val x = indexToX(i)
                        val y = priceToY(v)
                        if (x in 0f..plotWidth) {
                            if (!started) {
                                vwapPath.moveTo(x, y)
                                started = true
                            } else {
                                vwapPath.lineTo(x, y)
                            }
                        }
                    }
                }
                if (started) {
                    drawPath(
                        path = vwapPath,
                        color = CyanVwap,
                        style = Stroke(width = 2.6f)
                    )
                }
            }

            // 6. Liquidity Sweeps, MSS, BOS / CHOCH Markers
            if (annotations != null) {
                if (AnnotationLayer.SWEEPS in enabledLayers) {
                    annotations.liquiditySweeps.forEach { m ->
                        if (m.candleIndex in leftIndex..rightIndex) {
                            val cx = indexToX(m.candleIndex)
                            val y = priceToY(m.price)
                            val color = if (m.isBullish) EmeraldBright else AmberNeutral
                            val markerY = if (m.isBullish) y + 24f else y - 16f
                            drawCircle(
                                color = color,
                                radius = 6f,
                                center = Offset(cx, y)
                            )
                            val paint = Paint().apply {
                                isAntiAlias = true
                                this.color = color.toArgb()
                                textSize = 20f
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                if (m.isBullish) "▲ SWEEP" else "▼ SWEEP",
                                (cx - 34f).coerceIn(4f, plotWidth - 90f),
                                markerY.coerceIn(topPadding + 16f, topPadding + plotHeight - 6f),
                                paint
                            )
                        }
                    }
                }

                if (AnnotationLayer.MSS in enabledLayers) {
                    annotations.mssMarkers.forEach { m ->
                        if (m.candleIndex in leftIndex..rightIndex) {
                            val cx = indexToX(m.candleIndex)
                            val y = priceToY(m.price)
                            val color = if (m.isBullish) EmeraldBright else CrimsonBearish
                            val paint = Paint().apply {
                                isAntiAlias = true
                                this.color = color.toArgb()
                                textSize = 21f
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                m.label,
                                (cx - 26f).coerceIn(4f, plotWidth - 70f),
                                (if (m.isBullish) y - 14f else y + 24f).coerceIn(topPadding + 16f, topPadding + plotHeight - 6f),
                                paint
                            )
                        }
                    }
                }

                if (AnnotationLayer.BOS_CHOCH in enabledLayers) {
                    annotations.bosChochMarkers.forEach { m ->
                        if (m.candleIndex in leftIndex..rightIndex && m.price in paddedMin..paddedMax) {
                            val cx = indexToX(m.candleIndex)
                            val y = priceToY(m.price)
                            val lineStart = max(0f, cx - candleWidthPx * 6f)
                            drawLine(
                                color = BlueStructure,
                                start = Offset(lineStart, y),
                                end = Offset(cx, y),
                                strokeWidth = 2f
                            )
                            val paint = Paint().apply {
                                isAntiAlias = true
                                color = BlueStructure.toArgb()
                                textSize = 20f
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                m.label,
                                (cx - 38f).coerceIn(4f, plotWidth - 80f),
                                (y - 6f).coerceIn(topPadding + 16f, topPadding + plotHeight - 6f),
                                paint
                            )
                        }
                    }
                }
            }

            // 7. Entry, Stop Loss, Targets (TP1, TP2)
            if (annotations != null && AnnotationLayer.TRADE_SETUP in enabledLayers) {
                annotations.tradeLevels.forEach { lvl ->
                    val color = when (lvl.category) {
                        "ENTRY" -> CyanVwap
                        "SL" -> CrimsonBearish
                        "TP1", "TP2" -> EmeraldBright
                        else -> AmberNeutral
                    }
                    drawHorizontalAnnotation(
                        price = lvl.price,
                        label = lvl.label,
                        color = color,
                        dashed = lvl.category != "ENTRY",
                        strokeWidth = 2.6f,
                        startIndex = max(0, candles.lastIndex - 35)
                    )
                }
            }

            // 8. Interactive Crosshair
            selectedIndex?.let { selIdx ->
                if (selIdx in leftIndex..rightIndex) {
                    val c = candles[selIdx]
                    val cx = indexToX(selIdx)
                    val cy = priceToY(c.close)
                    drawLine(
                        color = TextSecondary.copy(alpha = 0.45f),
                        start = Offset(cx, topPadding),
                        end = Offset(cx, topPadding + plotHeight),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                    drawLine(
                        color = TextSecondary.copy(alpha = 0.45f),
                        start = Offset(0f, cy),
                        end = Offset(plotWidth, cy),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                }
            }
        }

        // Crosshair OHLCV HUD Overlay
        val inspectedIdx = (selectedIndex ?: candles.lastIndex).coerceIn(0, candles.lastIndex)
        val inspected = candles[inspectedIdx]
        val vwapVal = annotations?.vwapSeries?.getOrNull(inspectedIdx)

        Surface(
            color = TerminalCard.copy(alpha = 0.88f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeFormat.format(Date(inspected.timeSec * 1000L)),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val cColor = if (inspected.isBullish) EmeraldBright else CrimsonBearish
                    Text(
                        text = "O:${MarketStructureEngine.formatPrice(inspected.open)} H:${MarketStructureEngine.formatPrice(inspected.high)} L:${MarketStructureEngine.formatPrice(inspected.low)} C:${MarketStructureEngine.formatPrice(inspected.close)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cColor
                    )
                }
                if (vwapVal != null) {
                    Text(
                        text = "VWAP: ${MarketStructureEngine.formatPrice(vwapVal)} • Vol: ${"%.2f".format(inspected.volume)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanVwap
                    )
                }
            }
        }
    }
}
