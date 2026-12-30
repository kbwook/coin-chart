package com.bitcointracer.app.feature.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.analysis.TechnicalIndicators
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.OscillatorIndicatorType
import kotlin.math.abs

@Composable
fun OscillatorSubChart(
    candles: List<Candle>,
    type: OscillatorIndicatorType,
    modifier: Modifier = Modifier
) {
    val slice = remember(candles) { candles.takeLast(60) }
    val rsiSeries = remember(candles, type) { if (type == OscillatorIndicatorType.RSI) TechnicalIndicators.rsi(candles).takeLast(60) else emptyList() }
    val macdSeries = remember(candles, type) { if (type == OscillatorIndicatorType.MACD) TechnicalIndicators.macd(candles).takeLast(60) else emptyList() }
    val stochSeries = remember(candles, type) {
        when (type) {
            OscillatorIndicatorType.STOCHASTIC -> TechnicalIndicators.stochastic(candles).takeLast(60)
            OscillatorIndicatorType.STOCH_RSI -> TechnicalIndicators.stochRsi(candles).takeLast(60)
            else -> emptyList()
        }
    }
    val atrSeries = remember(candles, type) { if (type == OscillatorIndicatorType.ATR) TechnicalIndicators.atr(candles).takeLast(60) else emptyList() }
    val adxSeries = remember(candles, type) { if (type == OscillatorIndicatorType.ADX) TechnicalIndicators.adx(candles).takeLast(60) else emptyList() }
    val obvSeries = remember(candles, type) { if (type == OscillatorIndicatorType.OBV) TechnicalIndicators.obv(candles).takeLast(60) else emptyList() }
    val cvdSeries = remember(candles, type) { if (type == OscillatorIndicatorType.CVD) TechnicalIndicators.cvd(candles).takeLast(60) else emptyList() }

    val latestLabel = when (type) {
        OscillatorIndicatorType.VOLUME -> "${type.label} ${String.format("%.2f", slice.lastOrNull()?.volume ?: 0.0)}"
        OscillatorIndicatorType.RSI -> "${type.label}: ${String.format("%.1f", rsiSeries.lastOrNull() ?: 50.0)}"
        OscillatorIndicatorType.MACD -> "${type.label}: ${String.format("%.1f", macdSeries.lastOrNull()?.histogram ?: 0.0)}"
        OscillatorIndicatorType.STOCHASTIC, OscillatorIndicatorType.STOCH_RSI ->
            "${type.label}: K=${String.format("%.1f", stochSeries.lastOrNull()?.k ?: 50.0)}"
        OscillatorIndicatorType.ATR -> "${type.label}: ${String.format("%,.0f", atrSeries.lastOrNull() ?: 0.0)}"
        OscillatorIndicatorType.ADX -> "${type.label}: ${String.format("%.1f", adxSeries.lastOrNull() ?: 0.0)}"
        OscillatorIndicatorType.OBV -> "${type.label}: ${String.format("%.0f", obvSeries.lastOrNull() ?: 0.0)}"
        OscillatorIndicatorType.CVD -> "${type.label}: ${String.format("%.2f", cvdSeries.lastOrNull() ?: 0.0)}"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(78.dp)
            .background(TradingColors.Surface.copy(alpha = 0.7f))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(top = 18.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)) {
            if (slice.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            val stepX = w / slice.size.coerceAtLeast(1)

            when (type) {
                OscillatorIndicatorType.VOLUME -> {
                    val maxV = slice.maxOf { it.volume }.coerceAtLeast(1e-9)
                    slice.forEachIndexed { idx, c ->
                        val barH = ((c.volume / maxV) * h).toFloat()
                        val col = if (c.isBullish) TradingColors.Bullish.copy(alpha = 0.65f) else TradingColors.Bearish.copy(alpha = 0.65f)
                        drawRect(col, Offset(idx * stepX + 1f, h - barH), Size((stepX - 2f).coerceAtLeast(1.5f), barH))
                    }
                }

                OscillatorIndicatorType.RSI -> {
                    val y70 = h * 0.3f
                    val y30 = h * 0.7f
                    drawLine(TradingColors.Bearish.copy(alpha = 0.4f), Offset(0f, y70), Offset(w, y70), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    drawLine(TradingColors.Bullish.copy(alpha = 0.4f), Offset(0f, y30), Offset(w, y30), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    drawSimpleLine(rsiSeries, 0.0, 100.0, stepX, h, TradingColors.AccentPurple)
                }

                OscillatorIndicatorType.MACD -> {
                    val vals = macdSeries.filterNotNull()
                    if (vals.isNotEmpty()) {
                        val maxAbs = vals.maxOf { maxOf(abs(it.macd), abs(it.signal), abs(it.histogram)) }.coerceAtLeast(1e-6)
                        val zeroY = h / 2f
                        drawLine(TradingColors.Border, Offset(0f, zeroY), Offset(w, zeroY), 1f)
                        macdSeries.forEachIndexed { idx, pt ->
                            if (pt != null) {
                                val bh = ((pt.histogram / maxAbs) * (h / 2f)).toFloat()
                                val col = if (pt.histogram >= 0) TradingColors.Bullish.copy(alpha = 0.6f) else TradingColors.Bearish.copy(alpha = 0.6f)
                                drawRect(col, Offset(idx * stepX + 1f, if (bh >= 0) zeroY - bh else zeroY), Size((stepX - 2f).coerceAtLeast(1.5f), abs(bh)))
                            }
                        }
                        drawSimpleLine(macdSeries.map { it?.macd }, -maxAbs, maxAbs, stepX, h, TradingColors.AccentBlue)
                        drawSimpleLine(macdSeries.map { it?.signal }, -maxAbs, maxAbs, stepX, h, TradingColors.AccentAmber)
                    }
                }

                OscillatorIndicatorType.STOCHASTIC, OscillatorIndicatorType.STOCH_RSI -> {
                    drawLine(TradingColors.Border, Offset(0f, h * 0.2f), Offset(w, h * 0.2f), 1f)
                    drawLine(TradingColors.Border, Offset(0f, h * 0.8f), Offset(w, h * 0.8f), 1f)
                    drawSimpleLine(stochSeries.map { it?.k }, 0.0, 100.0, stepX, h, TradingColors.AccentCyan)
                    drawSimpleLine(stochSeries.map { it?.d }, 0.0, 100.0, stepX, h, TradingColors.AccentPink)
                }

                OscillatorIndicatorType.ATR -> {
                    val vals = atrSeries.filterNotNull()
                    if (vals.isNotEmpty()) {
                        drawSimpleLine(atrSeries, vals.min(), vals.max(), stepX, h, TradingColors.AccentAmber)
                    }
                }

                OscillatorIndicatorType.ADX -> {
                    drawLine(TradingColors.AccentAmber.copy(alpha = 0.45f), Offset(0f, h * 0.6f), Offset(w, h * 0.6f), 1f)
                    drawSimpleLine(adxSeries, 0.0, 60.0, stepX, h, TradingColors.AccentBlue)
                }

                OscillatorIndicatorType.OBV -> {
                    if (obvSeries.isNotEmpty()) {
                        drawSimpleLine(obvSeries, obvSeries.min(), obvSeries.max(), stepX, h, TradingColors.Bullish)
                    }
                }

                OscillatorIndicatorType.CVD -> {
                    if (cvdSeries.isNotEmpty()) {
                        val color = if (cvdSeries.last() >= cvdSeries.first()) TradingColors.Bullish else TradingColors.Bearish
                        drawSimpleLine(cvdSeries, cvdSeries.min(), cvdSeries.max(), stepX, h, color)
                    }
                }
            }
        }

        Text(
            text = latestLabel,
            color = TradingColors.TextSecondary,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSimpleLine(
    series: List<Double?>,
    minVal: Double,
    maxVal: Double,
    stepX: Float,
    height: Float,
    color: Color
) {
    val span = (maxVal - minVal).coerceAtLeast(1e-9)
    val path = Path()
    var started = false
    series.forEachIndexed { idx, v ->
        if (v != null) {
            val x = idx * stepX + stepX / 2f
            val y = height * (1f - ((v - minVal) / span).toFloat().coerceIn(0f, 1f))
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
    }
    if (started) drawPath(path, color, style = Stroke(width = 2.2f))
}
