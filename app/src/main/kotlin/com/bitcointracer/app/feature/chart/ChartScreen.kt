package com.bitcointracer.app.feature.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.model.ChartType
import com.bitcointracer.domain.model.DrawingToolType
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.OscillatorIndicatorType
import com.bitcointracer.domain.model.OverlayIndicatorType
import com.bitcointracer.domain.model.PriceScaleMode
import com.bitcointracer.domain.model.SignalBias
import com.bitcointracer.domain.model.Timeframe

@Composable
fun ChartScreen(
    state: ChartUiState,
    viewModel: ChartViewModel,
    onOpenDangunTab: () -> Unit
) {
    var showIndicatorDialog by remember { mutableStateOf(false) }
    var showDrawingBar by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TradingColors.Background)
    ) {
        // Top Header: Exchange switcher + Live Price + Kimchi Premium + Connection dot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TradingColors.Surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.isConnected) TradingColors.Bullish else TradingColors.Neutral)
                    )
                    Spacer(Modifier.width(6.dp))
                    Exchange.entries.forEach { ex ->
                        val selected = ex == state.exchange
                        Text(
                            text = ex.displayName,
                            color = if (selected) TradingColors.AccentBlue else TradingColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { viewModel.selectExchange(ex) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    val price = state.ticker?.price ?: state.candles.lastOrNull()?.close ?: 0.0
                    val changePct = state.ticker?.change24hPercent ?: 0.0
                    val changeColor = if (changePct >= 0) TradingColors.Bullish else TradingColors.Bearish
                    Text(
                        text = PriceFormatter.formatPrice(price, state.exchange.quoteCurrency),
                        color = TradingColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = PriceFormatter.formatPercent(changePct),
                        color = changeColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "김프 ${PriceFormatter.formatPercent(state.sentiment.kimchiPremiumPercent)}",
                        color = TradingColors.AccentAmber,
                        fontSize = 11.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.toggleMtfSplit() }) {
                    Icon(
                        Icons.Default.Splitscreen,
                        contentDescription = "MTF 분할",
                        tint = if (state.isMtfSplitEnabled) TradingColors.AccentBlue else TradingColors.TextSecondary
                    )
                }
                IconButton(onClick = { showDrawingBar = !showDrawingBar }) {
                    Icon(
                        Icons.Default.Create,
                        contentDescription = "드로잉",
                        tint = if (showDrawingBar || state.activeDrawingTool != DrawingToolType.NONE) TradingColors.AccentBlue else TradingColors.TextSecondary
                    )
                }
                IconButton(onClick = { showIndicatorDialog = true }) {
                    Icon(Icons.Default.Tune, contentDescription = "보조지표", tint = TradingColors.TextSecondary)
                }
                IconButton(onClick = { viewModel.refreshAll() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "새로고침", tint = TradingColors.TextSecondary)
                }
            }
        }

        // Dangun Quick Signal Strip (clickable to open Dangun tab)
        state.dangunSignal?.let { sig ->
            val badgeBg = when (sig.bias) {
                SignalBias.STRONG_BUY, SignalBias.BUY -> TradingColors.BullishSoft
                SignalBias.STRONG_SELL, SignalBias.SELL -> TradingColors.BearishSoft
                SignalBias.NEUTRAL_UNCERTAIN -> TradingColors.NeutralSoft
            }
            val badgeFg = when (sig.bias) {
                SignalBias.STRONG_BUY, SignalBias.BUY -> TradingColors.Bullish
                SignalBias.STRONG_SELL, SignalBias.SELL -> TradingColors.Bearish
                SignalBias.NEUTRAL_UNCERTAIN -> TradingColors.Neutral
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TradingColors.SurfaceElevated)
                    .clickable { onOpenDangunTab() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoGraph, contentDescription = null, tint = badgeFg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .background(badgeBg, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(sig.bias.label, color = badgeFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = sig.topPattern?.koreanName ?: "매수 ${sig.bullishScore}% : 매도 ${sig.bearishScore}%",
                        color = TradingColors.TextPrimary,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "무효화 ${PriceFormatter.formatCompactPrice(sig.invalidationPrice, state.exchange.quoteCurrency)}",
                    color = TradingColors.Bearish,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Timeframe + ChartType + Scale Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val sel = tf == state.timeframe
                Text(
                    text = tf.label,
                    color = if (sel) TradingColors.AccentBlue else TradingColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) TradingColors.SurfaceElevated else Color.Transparent)
                        .clickable { viewModel.selectTimeframe(tf) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            ChartType.entries.forEach { ct ->
                val sel = ct == state.chartType
                Text(
                    text = ct.label,
                    color = if (sel) Color(0xFF04131E) else TradingColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) TradingColors.AccentBlue else TradingColors.Surface)
                        .clickable { viewModel.selectChartType(ct) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            PriceScaleMode.entries.forEach { sm ->
                val sel = sm == state.scaleMode
                Text(
                    text = sm.label,
                    color = if (sel) TradingColors.AccentAmber else TradingColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { viewModel.selectScaleMode(sm) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Text(
                text = if (state.showDangunOverlays) "Dangun ON" else "Dangun OFF",
                color = if (state.showDangunOverlays) TradingColors.Bullish else TradingColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(TradingColors.Surface)
                    .clickable { viewModel.toggleDangunOverlays() }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }

        // Optional Drawing Tools Bar
        if (showDrawingBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TradingColors.Surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawingToolType.entries.filter { it != DrawingToolType.NONE }.forEach { tool ->
                    val sel = tool == state.activeDrawingTool
                    FilterChip(
                        selected = sel,
                        onClick = { viewModel.selectDrawingTool(tool) },
                        label = { Text(tool.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TradingColors.AccentBlue,
                            selectedLabelColor = Color(0xFF04131E)
                        )
                    )
                }
                IconButton(onClick = { viewModel.clearAllDrawings() }) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "드로잉 초기화", tint = TradingColors.Bearish)
                }
            }
        }

        // Main Chart Area (Supports MTF Split View!)
        TradingChartCanvas(
            candles = state.candles,
            quoteCurrency = state.exchange.quoteCurrency,
            chartType = state.chartType,
            scaleMode = state.scaleMode,
            activeOverlays = state.activeOverlays,
            showDangunOverlays = state.showDangunOverlays,
            dangunSignal = state.dangunSignal,
            volumeProfile = state.volumeProfile,
            footprintBars = state.footprintBars,
            drawings = state.drawings,
            activeDrawingTool = state.activeDrawingTool,
            onDrawingCompleted = { tool, t1, p1, t2, p2 ->
                viewModel.addDrawing(tool, t1, p1, t2, p2)
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (state.isMtfSplitEnabled) 0.55f else 1f)
        )

        if (state.isMtfSplitEnabled) {
            HorizontalDivider(color = TradingColors.AccentBlue.copy(alpha = 0.6f), thickness = 1.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TradingColors.Surface)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("상위 타임프레임 (MTF): ${state.secondaryTimeframe.label}", color = TradingColors.AccentBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Timeframe.H1, Timeframe.H4, Timeframe.D1, Timeframe.W1).forEach { tf ->
                        Text(
                            text = tf.label,
                            color = if (tf == state.secondaryTimeframe) TradingColors.AccentAmber else TradingColors.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { viewModel.selectSecondaryTimeframe(tf) }
                        )
                    }
                }
            }
            TradingChartCanvas(
                candles = state.secondaryCandles,
                quoteCurrency = state.exchange.quoteCurrency,
                chartType = ChartType.CANDLESTICK,
                scaleMode = state.scaleMode,
                activeOverlays = setOf(OverlayIndicatorType.EMA_9, OverlayIndicatorType.EMA_21),
                showDangunOverlays = false,
                dangunSignal = null,
                volumeProfile = null,
                footprintBars = emptyList(),
                drawings = emptyList(),
                activeDrawingTool = DrawingToolType.NONE,
                onDrawingCompleted = { _, _, _, _, _ -> },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
            )
        }

        // Stacked Lower Oscillators (Volume / RSI / MACD / CVD etc.)
        state.activeOscillators.forEach { osc ->
            HorizontalDivider(color = TradingColors.Border, thickness = 1.dp)
            OscillatorSubChart(candles = state.candles, type = osc)
        }
    }

    if (showIndicatorDialog) {
        IndicatorPickerDialog(
            activeOverlays = state.activeOverlays,
            activeOscillators = state.activeOscillators,
            onToggleOverlay = viewModel::toggleOverlay,
            onToggleOscillator = viewModel::toggleOscillator,
            onDismiss = { showIndicatorDialog = false }
        )
    }
}

@Composable
private fun IndicatorPickerDialog(
    activeOverlays: Set<OverlayIndicatorType>,
    activeOscillators: List<OscillatorIndicatorType>,
    onToggleOverlay: (OverlayIndicatorType) -> Unit,
    onToggleOscillator: (OscillatorIndicatorType) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TradingColors.Surface,
        title = { Text("기술적 보조지표 설정", color = TradingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("메인 차트 오버레이", color = TradingColors.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OverlayIndicatorType.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { ov ->
                            FilterChip(
                                selected = ov in activeOverlays,
                                onClick = { onToggleOverlay(ov) },
                                label = { Text(ov.label, fontSize = 10.sp) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("하단 오실레이터 (최대 3개)", color = TradingColors.AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OscillatorIndicatorType.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { osc ->
                            FilterChip(
                                selected = osc in activeOscillators,
                                onClick = { onToggleOscillator(osc) },
                                label = { Text(osc.label, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("완료", color = TradingColors.AccentBlue) }
        }
    )
}
