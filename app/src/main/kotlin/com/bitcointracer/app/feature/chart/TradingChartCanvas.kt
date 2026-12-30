package com.bitcointracer.app.feature.chart

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.analysis.TechnicalIndicators
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.ChartType
import com.bitcointracer.domain.model.DangunSignal
import com.bitcointracer.domain.model.DrawingObject
import com.bitcointracer.domain.model.DrawingToolType
import com.bitcointracer.domain.model.FootprintBar
import com.bitcointracer.domain.model.OverlayIndicatorType
import com.bitcointracer.domain.model.PatternDirection
import com.bitcointracer.domain.model.PriceScaleMode
import com.bitcointracer.domain.model.VolumeProfile
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun TradingChartCanvas(
    candles: List<Candle>,
    quoteCurrency: String,
    chartType: ChartType,
    scaleMode: PriceScaleMode,
    activeOverlays: Set<OverlayIndicatorType>,
    showDangunOverlays: Boolean,
    dangunSignal: DangunSignal?,
    volumeProfile: VolumeProfile?,
    footprintBars: List<FootprintBar>,
    drawings: List<DrawingObject>,
    activeDrawingTool: DrawingToolType,
    onDrawingCompleted: (DrawingToolType, Long, Double, Long, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayCandles = remember(candles, chartType) {
        if (chartType == ChartType.HEIKIN_ASHI) TechnicalIndicators.heikinAshi(candles) else candles
    }

    var visibleCount by remember { mutableFloatStateOf(55f) }
    var scrollOffsetBars by remember { mutableFloatStateOf(0f) }
    var crosshairIndex by remember { mutableStateOf<Int?>(null) }
    var pendingAnchor by remember { mutableStateOf<Pair<Long, Double>?>(null) }

    val total = displayCandles.size
    val clampedVisible = visibleCount.coerceIn(14f, maxOf(14f, total.toFloat()))
    val maxScroll = (total - clampedVisible).coerceAtLeast(0f)
    val clampedScroll = scrollOffsetBars.coerceIn(0f, maxScroll)

    val endIdx = (total - clampedScroll.roundToInt()).coerceIn(1, maxOf(1, total))
    val startIdx = (endIdx - clampedVisible.roundToInt()).coerceIn(0, maxOf(0, endIdx - 1))

    // Precompute overlay series
    val closes = remember(displayCandles) { displayCandles.map { it.close } }
    val sma20 = remember(closes, activeOverlays) { if (OverlayIndicatorType.SMA_20 in activeOverlays) TechnicalIndicators.sma(closes, 20) else emptyList() }
    val sma50 = remember(closes, activeOverlays) { if (OverlayIndicatorType.SMA_50 in activeOverlays) TechnicalIndicators.sma(closes, 50) else emptyList() }
    val sma200 = remember(closes, activeOverlays) { if (OverlayIndicatorType.SMA_200 in activeOverlays) TechnicalIndicators.sma(closes, 200) else emptyList() }
    val ema9 = remember(closes, activeOverlays) { if (OverlayIndicatorType.EMA_9 in activeOverlays) TechnicalIndicators.ema(closes, 9) else emptyList() }
    val ema21 = remember(closes, activeOverlays) { if (OverlayIndicatorType.EMA_21 in activeOverlays) TechnicalIndicators.ema(closes, 21) else emptyList() }
    val ema55 = remember(closes, activeOverlays) { if (OverlayIndicatorType.EMA_55 in activeOverlays) TechnicalIndicators.ema(closes, 55) else emptyList() }
    val wma20 = remember(closes, activeOverlays) { if (OverlayIndicatorType.WMA_20 in activeOverlays) TechnicalIndicators.wma(closes, 20) else emptyList() }
    val bb = remember(displayCandles, activeOverlays) { if (OverlayIndicatorType.BOLLINGER_BANDS in activeOverlays) TechnicalIndicators.bollingerBands(displayCandles) else emptyList() }
    val ichimoku = remember(displayCandles, activeOverlays) { if (OverlayIndicatorType.ICHIMOKU in activeOverlays) TechnicalIndicators.ichimoku(displayCandles) else emptyList() }
    val vwap = remember(displayCandles, activeOverlays) { if (OverlayIndicatorType.VWAP in activeOverlays) TechnicalIndicators.vwap(displayCandles) else emptyList() }
    val sar = remember(displayCandles, activeOverlays) { if (OverlayIndicatorType.PARABOLIC_SAR in activeOverlays) TechnicalIndicators.parabolicSar(displayCandles) else emptyList() }
    val supertrend = remember(displayCandles, activeOverlays) { if (OverlayIndicatorType.SUPERTREND in activeOverlays) TechnicalIndicators.supertrend(displayCandles) else emptyList() }

    val footprintByTs = remember(footprintBars) { footprintBars.associateBy { it.timestamp } }

    Box(
        modifier = modifier
            .background(TradingColors.Background)
    ) {
        if (displayCandles.isEmpty()) {
            Text(
                text = "차트 데이터 로딩 중...",
                color = TradingColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }

        val visibleSlice = displayCandles.subList(startIdx, endIdx)
        val rawMin = visibleSlice.minOf { it.low }
        val rawMax = visibleSlice.maxOf { it.high }
        val pad = ((rawMax - rawMin) * 0.08).coerceAtLeast(rawMin * 0.001)
        val minPrice = (rawMin - pad).coerceAtLeast(1e-6)
        val maxPrice = rawMax + pad
        val baseClose = visibleSlice.first().close.coerceAtLeast(1e-6)

        val axisWidthPx = 155f
        val topPadPx = 22f
        val bottomPadPx = 24f

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(total, activeDrawingTool) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (activeDrawingTool == DrawingToolType.NONE) {
                            if (zoom != 1f) {
                                visibleCount = (visibleCount / zoom).coerceIn(14f, maxOf(14f, total.toFloat()))
                            }
                            if (pan.x != 0f) {
                                val chartW = (size.width - axisWidthPx).coerceAtLeast(1f)
                                val barsDelta = pan.x / (chartW / clampedVisible)
                                scrollOffsetBars = (scrollOffsetBars + barsDelta).coerceIn(0f, maxScroll)
                            }
                        }
                    }
                }
                .pointerInput(startIdx, endIdx, minPrice, maxPrice, activeDrawingTool) {
                    detectTapGestures { offset ->
                        val chartW = (size.width - axisWidthPx).coerceAtLeast(1f)
                        val chartH = (size.height - topPadPx - bottomPadPx).coerceAtLeast(1f)
                        val count = (endIdx - startIdx).coerceAtLeast(1)
                        val stepX = chartW / count
                        val relIdx = (offset.x / stepX).toInt().coerceIn(0, count - 1)
                        val absIdx = (startIdx + relIdx).coerceIn(0, displayCandles.lastIndex)
                        val normY = ((offset.y - topPadPx) / chartH).coerceIn(0f, 1f)
                        val tappedPrice = maxPrice - normY * (maxPrice - minPrice)

                        if (activeDrawingTool != DrawingToolType.NONE) {
                            val ts = displayCandles[absIdx].timestamp
                            if (activeDrawingTool == DrawingToolType.HORIZONTAL_LINE ||
                                activeDrawingTool == DrawingToolType.VERTICAL_LINE ||
                                activeDrawingTool == DrawingToolType.TEXT_NOTE
                            ) {
                                onDrawingCompleted(activeDrawingTool, ts, tappedPrice, ts, tappedPrice)
                                pendingAnchor = null
                            } else {
                                val first = pendingAnchor
                                if (first == null) {
                                    pendingAnchor = ts to tappedPrice
                                } else {
                                    onDrawingCompleted(activeDrawingTool, first.first, first.second, ts, tappedPrice)
                                    pendingAnchor = null
                                }
                            }
                        } else {
                            crosshairIndex = if (crosshairIndex == absIdx) null else absIdx
                        }
                    }
                }
        ) {
            val chartW = (size.width - axisWidthPx).coerceAtLeast(1f)
            val chartH = (size.height - topPadPx - bottomPadPx).coerceAtLeast(1f)
            val count = (endIdx - startIdx).coerceAtLeast(1)
            val stepX = chartW / count

            fun priceToY(p: Double): Float {
                val safeP = p.coerceAtLeast(1e-6)
                val norm = when (scaleMode) {
                    PriceScaleMode.LINEAR, PriceScaleMode.PERCENT ->
                        ((safeP - minPrice) / (maxPrice - minPrice)).toFloat()
                    PriceScaleMode.LOG ->
                        ((ln(safeP) - ln(minPrice)) / (ln(maxPrice) - ln(minPrice))).toFloat()
                }
                return topPadPx + chartH * (1f - norm.coerceIn(-0.2f, 1.2f))
            }

            fun indexToX(absIdx: Int): Float = (absIdx - startIdx + 0.5f) * stepX

            // 1. Grid & Right Price Axis
            val gridPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#94A3B8")
                textSize = 26f
                isAntiAlias = true
            }
            val gridLines = 5
            for (g in 0..gridLines) {
                val ratio = g.toFloat() / gridLines
                val y = topPadPx + chartH * ratio
                drawLine(
                    color = TradingColors.Border.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(chartW, y),
                    strokeWidth = 1f
                )
                val pVal = maxPrice - ratio * (maxPrice - minPrice)
                val label = if (scaleMode == PriceScaleMode.PERCENT) {
                    PriceFormatter.formatPercent(((pVal - baseClose) / baseClose) * 100.0)
                } else {
                    PriceFormatter.formatCompactPrice(pVal, quoteCurrency)
                }
                drawContext.canvas.nativeCanvas.drawText(label, chartW + 10f, y + 9f, gridPaint)
            }

            // 2. VPVR (Volume Profile Visible Range) on right edge
            if (OverlayIndicatorType.VPVR in activeOverlays && volumeProfile != null) {
                val maxBinVol = volumeProfile.bins.maxOfOrNull { it.totalVolume }?.coerceAtLeast(1e-9) ?: 1.0
                val maxBarW = chartW * 0.22f
                volumeProfile.bins.forEach { bin ->
                    val yTop = priceToY(bin.priceHigh)
                    val yBot = priceToY(bin.priceLow)
                    val h = (yBot - yTop).coerceAtLeast(2f)
                    val w = ((bin.totalVolume / maxBinVol) * maxBarW).toFloat()
                    val buyW = if (bin.totalVolume > 0) w * (bin.buyVolume / bin.totalVolume).toFloat() else w * 0.5f
                    drawRect(
                        color = TradingColors.Bullish.copy(alpha = 0.22f),
                        topLeft = Offset(chartW - w, yTop),
                        size = Size(buyW, h)
                    )
                    drawRect(
                        color = TradingColors.Bearish.copy(alpha = 0.22f),
                        topLeft = Offset(chartW - w + buyW, yTop),
                        size = Size((w - buyW).coerceAtLeast(0f), h)
                    )
                }
                // POC line
                val pocY = priceToY(volumeProfile.pocPrice)
                drawLine(
                    color = TradingColors.AccentAmber.copy(alpha = 0.85f),
                    start = Offset(0f, pocY),
                    end = Offset(chartW, pocY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            }

            // 3. Bollinger Bands / Ichimoku Clouds (behind candles)
            if (OverlayIndicatorType.BOLLINGER_BANDS in activeOverlays && bb.size == total) {
                drawSeriesLine(bb.map { it?.upper }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentBlue.copy(alpha = 0.65f), 1.8f)
                drawSeriesLine(bb.map { it?.middle }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentBlue.copy(alpha = 0.4f), 1.4f)
                drawSeriesLine(bb.map { it?.lower }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentBlue.copy(alpha = 0.65f), 1.8f)
            }

            if (OverlayIndicatorType.ICHIMOKU in activeOverlays && ichimoku.size == total) {
                drawSeriesLine(ichimoku.map { it.tenkan }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentCyan, 1.8f)
                drawSeriesLine(ichimoku.map { it.kijun }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentPink, 1.8f)
                drawSeriesLine(ichimoku.map { it.senkouA }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.Bullish.copy(alpha = 0.55f), 1.5f)
                drawSeriesLine(ichimoku.map { it.senkouB }, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.Bearish.copy(alpha = 0.55f), 1.5f)
            }

            // 4. Main Price Series (Candlestick / Heikin Ashi / Line / Area / OHLC Bar / Footprint)
            when (chartType) {
                ChartType.CANDLESTICK, ChartType.HEIKIN_ASHI -> {
                    val bodyW = (stepX * 0.66f).coerceIn(2f, 24f)
                    for (i in startIdx until endIdx) {
                        val c = displayCandles[i]
                        val x = indexToX(i)
                        val color = if (c.isBullish) TradingColors.Bullish else TradingColors.Bearish
                        drawLine(color, Offset(x, priceToY(c.high)), Offset(x, priceToY(c.low)), strokeWidth = 2f)
                        val yOpen = priceToY(c.open)
                        val yClose = priceToY(c.close)
                        val top = minOf(yOpen, yClose)
                        val height = abs(yClose - yOpen).coerceAtLeast(2f)
                        drawRect(color, Offset(x - bodyW / 2f, top), Size(bodyW, height))
                    }
                }

                ChartType.OHLC_BAR -> {
                    val tickW = (stepX * 0.35f).coerceIn(2f, 12f)
                    for (i in startIdx until endIdx) {
                        val c = displayCandles[i]
                        val x = indexToX(i)
                        val color = if (c.isBullish) TradingColors.Bullish else TradingColors.Bearish
                        drawLine(color, Offset(x, priceToY(c.high)), Offset(x, priceToY(c.low)), strokeWidth = 2.2f)
                        drawLine(color, Offset(x - tickW, priceToY(c.open)), Offset(x, priceToY(c.open)), strokeWidth = 2.2f)
                        drawLine(color, Offset(x, priceToY(c.close)), Offset(x + tickW, priceToY(c.close)), strokeWidth = 2.2f)
                    }
                }

                ChartType.LINE, ChartType.AREA -> {
                    val path = Path()
                    val areaPath = Path()
                    for (i in startIdx until endIdx) {
                        val x = indexToX(i)
                        val y = priceToY(displayCandles[i].close)
                        if (i == startIdx) {
                            path.moveTo(x, y)
                            areaPath.moveTo(x, topPadPx + chartH)
                            areaPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            areaPath.lineTo(x, y)
                        }
                        if (i == endIdx - 1) {
                            areaPath.lineTo(x, topPadPx + chartH)
                            areaPath.close()
                        }
                    }
                    if (chartType == ChartType.AREA) {
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                listOf(TradingColors.AccentBlue.copy(alpha = 0.35f), Color.Transparent),
                                startY = topPadPx,
                                endY = topPadPx + chartH
                            )
                        )
                    }
                    drawPath(path, TradingColors.AccentBlue, style = Stroke(width = 3.2f))
                }

                ChartType.FOOTPRINT -> {
                    val cellW = (stepX * 0.84f).coerceIn(6f, 44f)
                    for (i in startIdx until endIdx) {
                        val c = displayCandles[i]
                        val x = indexToX(i)
                        val fp = footprintByTs[c.timestamp]
                        drawLine(TradingColors.TextMuted.copy(alpha = 0.6f), Offset(x, priceToY(c.high)), Offset(x, priceToY(c.low)), strokeWidth = 1.5f)
                        if (fp != null && fp.cells.isNotEmpty()) {
                            val maxCellVol = fp.cells.maxOf { it.totalVolume }.coerceAtLeast(1e-9)
                            val cellH = ((priceToY(c.low) - priceToY(c.high)) / fp.cells.size).coerceAtLeast(4f)
                            fp.cells.forEach { cell ->
                                val cy = priceToY(cell.priceLevel)
                                val intensity = (cell.totalVolume / maxCellVol).toFloat().coerceIn(0.18f, 0.92f)
                                val fillColor = if (cell.delta >= 0) {
                                    TradingColors.Bullish.copy(alpha = intensity)
                                } else {
                                    TradingColors.Bearish.copy(alpha = intensity)
                                }
                                drawRect(
                                    color = fillColor,
                                    topLeft = Offset(x - cellW / 2f, cy - cellH / 2f),
                                    size = Size(cellW, (cellH - 1f).coerceAtLeast(2f))
                                )
                                if (abs(cell.priceLevel - fp.pocPrice) < c.range * 0.08) {
                                    drawRect(
                                        color = TradingColors.AccentAmber,
                                        topLeft = Offset(x - cellW / 2f, cy - cellH / 2f),
                                        size = Size(cellW, (cellH - 1f).coerceAtLeast(2f)),
                                        style = Stroke(width = 2f)
                                    )
                                }
                            }
                        } else {
                            val color = if (c.isBullish) TradingColors.Bullish else TradingColors.Bearish
                            val yOpen = priceToY(c.open)
                            val yClose = priceToY(c.close)
                            drawRect(color, Offset(x - cellW / 3f, minOf(yOpen, yClose)), Size(cellW * 0.66f, abs(yClose - yOpen).coerceAtLeast(2f)))
                        }
                    }
                }
            }

            // 5. Moving Average & Trend Overlays
            if (OverlayIndicatorType.EMA_9 in activeOverlays) drawSeriesLine(ema9, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentAmber, 2.2f)
            if (OverlayIndicatorType.EMA_21 in activeOverlays) drawSeriesLine(ema21, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentBlue, 2.2f)
            if (OverlayIndicatorType.EMA_55 in activeOverlays) drawSeriesLine(ema55, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentPurple, 2.2f)
            if (OverlayIndicatorType.SMA_20 in activeOverlays) drawSeriesLine(sma20, startIdx, endIdx, ::indexToX, ::priceToY, Color(0xFF34D399), 2f)
            if (OverlayIndicatorType.SMA_50 in activeOverlays) drawSeriesLine(sma50, startIdx, endIdx, ::indexToX, ::priceToY, Color(0xFFF97316), 2f)
            if (OverlayIndicatorType.SMA_200 in activeOverlays) drawSeriesLine(sma200, startIdx, endIdx, ::indexToX, ::priceToY, Color(0xFFE11D48), 2.5f)
            if (OverlayIndicatorType.WMA_20 in activeOverlays) drawSeriesLine(wma20, startIdx, endIdx, ::indexToX, ::priceToY, TradingColors.AccentCyan, 2f)
            if (OverlayIndicatorType.VWAP in activeOverlays) drawSeriesLine(vwap, startIdx, endIdx, ::indexToX, ::priceToY, Color(0xFFE879F9), 2.4f)

            if (OverlayIndicatorType.PARABOLIC_SAR in activeOverlays && sar.size == total) {
                for (i in startIdx until endIdx) {
                    val v = sar[i] ?: continue
                    val color = if (v < displayCandles[i].close) TradingColors.Bullish else TradingColors.Bearish
                    drawCircle(color, radius = 3.5f, center = Offset(indexToX(i), priceToY(v)))
                }
            }

            if (OverlayIndicatorType.SUPERTREND in activeOverlays && supertrend.size == total) {
                for (i in (startIdx + 1) until endIdx) {
                    val p0 = supertrend[i - 1] ?: continue
                    val p1 = supertrend[i] ?: continue
                    val color = if (p1.isBullish) TradingColors.Bullish else TradingColors.Bearish
                    drawLine(color, Offset(indexToX(i - 1), priceToY(p0.value)), Offset(indexToX(i), priceToY(p1.value)), strokeWidth = 2.6f)
                }
            }

            // 6. Dangun Chart Actionable Overlays (Pattern + Entry / Stop-Loss / Target + Invalidation)
            if (showDangunOverlays && dangunSignal != null) {
                val invY = priceToY(dangunSignal.invalidationPrice)
                drawLine(
                    color = TradingColors.Bearish,
                    start = Offset(0f, invY),
                    end = Offset(chartW, invY),
                    strokeWidth = 2.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f))
                )
                val badgePaint = Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 24f
                    isAntiAlias = true
                    isFakeBoldText = true
                }
                drawRect(
                    color = TradingColors.Bearish.copy(alpha = 0.88f),
                    topLeft = Offset(8f, (invY - 28f).coerceAtLeast(topPadPx)),
                    size = Size(230f, 30f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "무효화 ${PriceFormatter.formatCompactPrice(dangunSignal.invalidationPrice, quoteCurrency)}",
                    16f,
                    (invY - 5f).coerceAtLeast(topPadPx + 22f),
                    badgePaint
                )

                val pat = dangunSignal.topPattern
                if (pat != null) {
                    val entryY = priceToY(pat.entryPrice)
                    val slY = priceToY(pat.stopLoss)
                    val tp1Y = priceToY(pat.target1)
                    val zoneStartX = indexToX(pat.startIndex.coerceIn(startIdx, endIdx - 1)).coerceAtLeast(0f)

                    // Profit zone
                    drawRect(
                        color = TradingColors.Bullish.copy(alpha = 0.12f),
                        topLeft = Offset(zoneStartX, minOf(entryY, tp1Y)),
                        size = Size((chartW - zoneStartX).coerceAtLeast(20f), abs(tp1Y - entryY))
                    )
                    // Risk zone
                    drawRect(
                        color = TradingColors.Bearish.copy(alpha = 0.12f),
                        topLeft = Offset(zoneStartX, minOf(entryY, slY)),
                        size = Size((chartW - zoneStartX).coerceAtLeast(20f), abs(slY - entryY))
                    )
                    drawLine(TradingColors.AccentBlue, Offset(zoneStartX, entryY), Offset(chartW, entryY), strokeWidth = 2f)
                    drawLine(TradingColors.Bullish, Offset(zoneStartX, tp1Y), Offset(chartW, tp1Y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))

                    // Anchor points polyline
                    if (pat.anchorPoints.size >= 2) {
                        val patColor = if (pat.direction == PatternDirection.BEARISH) TradingColors.Bearish else TradingColors.AccentAmber
                        for (k in 1 until pat.anchorPoints.size) {
                            val a = pat.anchorPoints[k - 1]
                            val b = pat.anchorPoints[k]
                            drawLine(
                                color = patColor,
                                start = Offset(indexToX(a.index), priceToY(a.price)),
                                end = Offset(indexToX(b.index), priceToY(b.price)),
                                strokeWidth = 3.2f
                            )
                        }
                    }
                }
            }

            // 7. User Saved Drawings
            drawings.forEach { d ->
                val idx1 = displayCandles.indexOfLast { it.timestamp <= d.startTime }.coerceIn(0, displayCandles.lastIndex)
                val idx2 = displayCandles.indexOfLast { it.timestamp <= d.endTime }.coerceIn(0, displayCandles.lastIndex)
                val x1 = indexToX(idx1)
                val y1 = priceToY(d.startPrice)
                val x2 = indexToX(idx2)
                val y2 = priceToY(d.endPrice)
                val color = Color(d.colorArgb)
                when (d.type) {
                    DrawingToolType.HORIZONTAL_LINE -> {
                        drawLine(color, Offset(0f, y1), Offset(chartW, y1), strokeWidth = 2.4f)
                    }
                    DrawingToolType.VERTICAL_LINE -> {
                        drawLine(color, Offset(x1, topPadPx), Offset(x1, topPadPx + chartH), strokeWidth = 2.4f)
                    }
                    DrawingToolType.TREND_LINE, DrawingToolType.RULER -> {
                        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.8f)
                        drawCircle(color, 6f, Offset(x1, y1))
                        drawCircle(color, 6f, Offset(x2, y2))
                    }
                    DrawingToolType.RECTANGLE -> {
                        drawRect(color.copy(alpha = 0.16f), Offset(minOf(x1, x2), minOf(y1, y2)), Size(abs(x2 - x1).coerceAtLeast(8f), abs(y2 - y1).coerceAtLeast(8f)))
                        drawRect(color, Offset(minOf(x1, x2), minOf(y1, y2)), Size(abs(x2 - x1).coerceAtLeast(8f), abs(y2 - y1).coerceAtLeast(8f)), style = Stroke(2f))
                    }
                    DrawingToolType.FIBONACCI -> {
                        val levels = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
                        levels.forEach { lv ->
                            val fp = d.startPrice + (d.endPrice - d.startPrice) * lv
                            val fy = priceToY(fp)
                            drawLine(TradingColors.AccentPurple.copy(alpha = 0.8f), Offset(minOf(x1, x2), fy), Offset(chartW, fy), strokeWidth = 1.6f)
                        }
                    }
                    DrawingToolType.PARALLEL_CHANNEL -> {
                        val offsetPx = 40f
                        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.4f)
                        drawLine(color.copy(alpha = 0.7f), Offset(x1, y1 - offsetPx), Offset(x2, y2 - offsetPx), strokeWidth = 2f)
                    }
                    DrawingToolType.LONG_POSITION, DrawingToolType.SHORT_POSITION -> {
                        val isLong = d.type == DrawingToolType.LONG_POSITION
                        val profitColor = if (isLong) TradingColors.Bullish else TradingColors.Bearish
                        drawRect(profitColor.copy(alpha = 0.18f), Offset(minOf(x1, x2), minOf(y1, y2)), Size(abs(x2 - x1).coerceAtLeast(40f), abs(y2 - y1).coerceAtLeast(16f)))
                        drawLine(profitColor, Offset(minOf(x1, x2), y1), Offset(maxOf(x1, x2).coerceAtLeast(x1 + 40f), y1), strokeWidth = 2.5f)
                    }
                    else -> {
                        drawCircle(TradingColors.AccentAmber, 8f, Offset(x1, y1))
                    }
                }
            }

            // 8. Live Current Price Dashed Line
            val lastPrice = displayCandles.last().close
            val lastY = priceToY(lastPrice)
            val lastColor = if (displayCandles.last().isBullish) TradingColors.Bullish else TradingColors.Bearish
            drawLine(
                color = lastColor.copy(alpha = 0.85f),
                start = Offset(0f, lastY),
                end = Offset(chartW, lastY),
                strokeWidth = 1.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            drawRect(lastColor, Offset(chartW + 2f, lastY - 16f), Size(axisWidthPx - 4f, 32f))
            val curPaint = Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 24f
                isAntiAlias = true
                isFakeBoldText = true
            }
            drawContext.canvas.nativeCanvas.drawText(
                PriceFormatter.formatCompactPrice(lastPrice, quoteCurrency),
                chartW + 8f,
                lastY + 8f,
                curPaint
            )

            // 9. Crosshair
            crosshairIndex?.let { idx ->
                if (idx in startIdx until endIdx) {
                    val cx = indexToX(idx)
                    val cy = priceToY(displayCandles[idx].close)
                    drawLine(TradingColors.TextSecondary.copy(alpha = 0.65f), Offset(cx, topPadPx), Offset(cx, topPadPx + chartH), 1.5f)
                    drawLine(TradingColors.TextSecondary.copy(alpha = 0.65f), Offset(0f, cy), Offset(chartW, cy), 1.5f)
                    drawCircle(TradingColors.AccentBlue, 6f, Offset(cx, cy))
                }
            }
        }

        // Crosshair OHLCV Tooltip
        crosshairIndex?.takeIf { it in displayCandles.indices }?.let { idx ->
            val c = displayCandles[idx]
            val delta = c.buyVolume - c.sellVolume
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(TradingColors.SurfaceElevated.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "O:${PriceFormatter.formatCompactPrice(c.open, quoteCurrency)}  " +
                        "H:${PriceFormatter.formatCompactPrice(c.high, quoteCurrency)}  " +
                        "L:${PriceFormatter.formatCompactPrice(c.low, quoteCurrency)}  " +
                        "C:${PriceFormatter.formatCompactPrice(c.close, quoteCurrency)}  " +
                        "Δ:${PriceFormatter.formatVolume(delta)}",
                    color = TradingColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Drawing Tool Hint
        if (activeDrawingTool != DrawingToolType.NONE) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(TradingColors.AccentBlue.copy(alpha = 0.9f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                val hint = if (pendingAnchor == null) {
                    "${activeDrawingTool.label}: 차트에서 시작 지점을 탭하세요"
                } else {
                    "${activeDrawingTool.label}: 끝 지점을 탭하여 완성하세요"
                }
                Text(text = hint, color = Color(0xFF04131E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun DrawScope.drawSeriesLine(
    series: List<Double?>,
    startIdx: Int,
    endIdx: Int,
    indexToX: (Int) -> Float,
    priceToY: (Double) -> Float,
    color: Color,
    strokeWidth: Float
) {
    if (series.size < endIdx) return
    val path = Path()
    var started = false
    for (i in startIdx until endIdx) {
        val v = series[i] ?: continue
        val x = indexToX(i)
        val y = priceToY(v)
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    if (started) {
        drawPath(path, color = color, style = Stroke(width = strokeWidth))
    }
}
