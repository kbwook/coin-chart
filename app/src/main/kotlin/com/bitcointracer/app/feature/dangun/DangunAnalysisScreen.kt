package com.bitcointracer.app.feature.dangun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitcointracer.app.feature.chart.ChartUiState
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.model.AlertConditionType
import com.bitcointracer.domain.model.PatternDirection
import com.bitcointracer.domain.model.PatternMatch
import com.bitcointracer.domain.model.SignalBias
import com.bitcointracer.domain.model.SignalFactor

@Composable
fun DangunAnalysisScreen(
    state: ChartUiState,
    onRegisterInvalidationAlert: (AlertConditionType, Double, String) -> Unit
) {
    val signal = state.dangunSignal
    val quote = state.exchange.quoteCurrency

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TradingColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Dangun 차트 실시간 분석 (${state.exchange.displayName} · ${state.timeframe.label})",
                color = TradingColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (signal == null) {
            item {
                Text("분석 데이터를 계산하는 중입니다...", color = TradingColors.TextSecondary)
            }
            return@LazyColumn
        }

        // 1. Signal Bias + Bullish/Bearish Weight Bar + Uncertainty Honesty
        item {
            val biasColor = when (signal.bias) {
                SignalBias.STRONG_BUY, SignalBias.BUY -> TradingColors.Bullish
                SignalBias.STRONG_SELL, SignalBias.SELL -> TradingColors.Bearish
                SignalBias.NEUTRAL_UNCERTAIN -> TradingColors.Neutral
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(biasColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(signal.bias.label, color = biasColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "매수 ${signal.bullishScore}%  vs  매도 ${signal.bearishScore}%",
                            color = TradingColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Dual weight bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    ) {
                        val bullW = signal.bullishScore.coerceIn(5, 95).toFloat()
                        val bearW = (100f - bullW).coerceAtLeast(5f)
                        Box(modifier = Modifier.weight(bullW).height(10.dp).background(TradingColors.Bullish))
                        Box(modifier = Modifier.weight(bearW).height(10.dp).background(TradingColors.Bearish))
                    }

                    Text(signal.summary, color = TradingColors.TextSecondary, fontSize = 12.sp)

                    // Honesty on Uncertainty Banner
                    signal.uncertaintyNotice?.let { notice ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TradingColors.NeutralSoft, RoundedCornerShape(8.dp))
                                .border(1.dp, TradingColors.Neutral.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text("불확실성 경고 (관망 권고)\n$notice", color = TradingColors.Neutral, fontSize = 12.sp)
                        }
                    }

                    // CVD Divergence Banner
                    signal.cvdDivergence?.let { div ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TradingColors.AccentPurple.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text("오더플로우 다이버전스: $div", color = TradingColors.AccentPurple, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // 2. Explicit Invalidation ("Wrong") Price Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = TradingColors.BearishSoft),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("시나리오 무효화 가격 (Invalidation / 손절 기준)", color = TradingColors.Bearish, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = PriceFormatter.formatPrice(signal.invalidationPrice, quote),
                        color = TradingColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(signal.invalidationReason, color = TradingColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            onRegisterInvalidationAlert(
                                AlertConditionType.INVALIDATION_BREACH,
                                signal.invalidationPrice,
                                "Dangun 무효화 가격(${PriceFormatter.formatCompactPrice(signal.invalidationPrice, quote)}) 이탈"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TradingColors.Bearish)
                    ) {
                        Text("무효화 가격 이탈 알림 등록", fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }

        // 3. Transparent Reasoning Line-by-Line Factor Breakdown
        item {
            Text("항목별 투명 시그널 근거 (Factor Breakdown)", color = TradingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        items(signal.factors) { factor ->
            FactorRowCard(factor)
        }

        // 4. Real-Time Detected Chart Patterns (Entry / SL / TP1 / TP2 / R:R)
        item {
            Text(
                text = "자동 감지된 차트 패턴 (${signal.detectedPatterns.size}건)",
                color = TradingColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (signal.detectedPatterns.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface)) {
                    Text(
                        "현재 타임프레임에서 명확한 차트 패턴이 형성되지 않았습니다.",
                        color = TradingColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(signal.detectedPatterns, key = { it.id }) { pattern ->
                PatternDetailCard(pattern, quote)
            }
        }

        // 5. Live Order Book Depth (DOM) & Whale Trade Tape
        item {
            Text("실시간 오더플로우 (호가창 · 고래 체결)", color = TradingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OrderFlowSection(state)
        }
    }
}

@Composable
private fun FactorRowCard(factor: SignalFactor) {
    val accent = if (factor.isBullish) TradingColors.Bullish else TradingColors.Bearish
    Card(
        colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(accent.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(factor.category, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(factor.title, color = TradingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Text(factor.detail, color = TradingColors.TextSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (factor.isBullish) "+${factor.weight}" else "-${factor.weight}",
                color = accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PatternDetailCard(pattern: PatternMatch, quoteCurrency: String) {
    val dirColor = when (pattern.direction) {
        PatternDirection.BULLISH -> TradingColors.Bullish
        PatternDirection.BEARISH -> TradingColors.Bearish
        PatternDirection.NEUTRAL -> TradingColors.Neutral
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${pattern.koreanName} (${pattern.category.label})", color = TradingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .background(dirColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("${pattern.direction.label} · ${pattern.confidence}%", color = dirColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(pattern.description, color = TradingColors.TextSecondary, fontSize = 12.sp)
            HorizontalDivider(color = TradingColors.Border)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LevelBadge("진입가", PriceFormatter.formatCompactPrice(pattern.entryPrice, quoteCurrency), TradingColors.AccentBlue)
                LevelBadge("손절가", PriceFormatter.formatCompactPrice(pattern.stopLoss, quoteCurrency), TradingColors.Bearish)
                LevelBadge("목표1", PriceFormatter.formatCompactPrice(pattern.target1, quoteCurrency), TradingColors.Bullish)
                LevelBadge("손익비", "1:${String.format("%.1f", pattern.riskRewardRatio)}", TradingColors.AccentAmber)
            }
        }
    }
}

@Composable
private fun LevelBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, color = TradingColors.TextMuted, fontSize = 10.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OrderFlowSection(state: ChartUiState) {
    val quote = state.exchange.quoteCurrency
    val book = state.orderBook
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Order Book Depth
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("호가창 (DOM)", color = TradingColors.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (book == null) {
                    Text("수신 대기 중", color = TradingColors.TextMuted, fontSize = 11.sp)
                } else {
                    val maxQ = (book.asks.take(6) + book.bids.take(6)).maxOfOrNull { it.quantity }?.coerceAtLeast(1e-6) ?: 1.0
                    book.asks.take(6).reversed().forEach { lv ->
                        val frac = (lv.quantity / maxQ).toFloat().coerceIn(0.05f, 1f)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(18.dp)
                                    .background(TradingColors.Bearish.copy(alpha = 0.2f))
                                    .align(Alignment.CenterEnd)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(PriceFormatter.formatCompactPrice(lv.price, quote), color = TradingColors.Bearish, fontSize = 10.sp)
                                Text(String.format("%.3f", lv.quantity), color = TradingColors.TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                    HorizontalDivider(color = TradingColors.Border)
                    book.bids.take(6).forEach { lv ->
                        val frac = (lv.quantity / maxQ).toFloat().coerceIn(0.05f, 1f)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(18.dp)
                                    .background(TradingColors.Bullish.copy(alpha = 0.2f))
                                    .align(Alignment.CenterEnd)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(PriceFormatter.formatCompactPrice(lv.price, quote), color = TradingColors.Bullish, fontSize = 10.sp)
                                Text(String.format("%.3f", lv.quantity), color = TradingColors.TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // Fast-Printing Trade Tape (with Whale Highlight)
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("실시간 체결 (고래 강조)", color = TradingColors.AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val trades = state.recentTrades.take(12)
                if (trades.isEmpty()) {
                    Text("체결 대기 중", color = TradingColors.TextMuted, fontSize = 11.sp)
                } else {
                    trades.forEach { t ->
                        val isWhale = t.quantity >= 0.5
                        val bg = if (isWhale) TradingColors.AccentAmber.copy(alpha = 0.18f) else Color.Transparent
                        val fg = if (t.isBuy) TradingColors.Bullish else TradingColors.Bearish
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = (if (isWhale) "★ " else "") + PriceFormatter.formatCompactPrice(t.price, quote),
                                color = fg,
                                fontSize = 10.sp,
                                fontWeight = if (isWhale) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = String.format("%.4f", t.quantity),
                                color = if (isWhale) TradingColors.AccentAmber else TradingColors.TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
