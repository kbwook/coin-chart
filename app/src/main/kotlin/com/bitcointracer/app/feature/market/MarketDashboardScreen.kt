package com.bitcointracer.app.feature.market

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitcointracer.app.feature.chart.ChartUiState
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.JournalEntry
import kotlin.math.abs

@Composable
fun MarketDashboardScreen(
    state: ChartUiState,
    journalEntries: List<JournalEntry>,
    onAddJournal: (Boolean, Double, Double, Double, Double, String) -> Unit,
    onDeleteJournal: (Long) -> Unit
) {
    val curPrice = state.ticker?.price ?: state.candles.lastOrNull()?.close ?: 100_000_000.0
    val defaultSl = state.dangunSignal?.invalidationPrice ?: (curPrice * 0.98)

    var seedInput by remember { mutableStateOf("10000000") }
    var riskPctInput by remember { mutableStateOf("2.0") }
    var entryInput by remember(curPrice) { mutableStateOf(String.format("%.0f", curPrice)) }
    var slInput by remember(defaultSl) { mutableStateOf(String.format("%.0f", defaultSl)) }
    var tpInput by remember(curPrice) { mutableStateOf(String.format("%.0f", curPrice * 1.04)) }
    var memoInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TradingColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("시장 심리 · 멀티 거래소 · 투자 일지", color = TradingColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        // 1. Multi-Exchange Comparison + Kimchi Premium
        item {
            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("3대 거래소 실시간 시세", color = TradingColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "김치프리미엄 ${PriceFormatter.formatPercent(state.sentiment.kimchiPremiumPercent)}",
                            color = TradingColors.AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Exchange.entries.forEach { ex ->
                        val t = state.allTickers[ex]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${ex.displayName} (${ex.symbol})", color = TradingColors.TextPrimary, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = t?.let { PriceFormatter.formatPrice(it.price, ex.quoteCurrency) } ?: "-",
                                    color = TradingColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val chg = t?.change24hPercent ?: 0.0
                                Text(
                                    text = PriceFormatter.formatPercent(chg),
                                    color = if (chg >= 0) TradingColors.Bullish else TradingColors.Bearish,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Sentiment & Derivatives
        item {
            val s = state.sentiment
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("공포·탐욕 지수", "${s.fearGreedValue} (${s.fearGreedLabel})", TradingColors.AccentAmber, Modifier.weight(1f))
                MetricBox("선물 펀딩비", PriceFormatter.formatPercent(s.fundingRatePercent), if (s.fundingRatePercent >= 0) TradingColors.Bullish else TradingColors.Bearish, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricBox("미결제약정 (OI)", "${PriceFormatter.formatVolume(s.openInterestBtc)} BTC", TradingColors.AccentBlue, Modifier.weight(1f))
                MetricBox("BTC 도미넌스", "${String.format("%.1f", s.btcDominancePercent)}%", TradingColors.AccentPurple, Modifier.weight(1f))
            }
        }

        // 3. Position Sizing & Risk Calculator
        item {
            val seed = seedInput.toDoubleOrNull() ?: 0.0
            val riskPct = (riskPctInput.toDoubleOrNull() ?: 2.0).coerceIn(0.1, 25.0)
            val entry = entryInput.toDoubleOrNull() ?: curPrice
            val sl = slInput.toDoubleOrNull() ?: defaultSl
            val tp = tpInput.toDoubleOrNull() ?: (curPrice * 1.04)

            val maxLoss = seed * (riskPct / 100.0)
            val stopDist = abs(entry - sl).coerceAtLeast(1.0)
            val sizeBtc = maxLoss / stopDist
            val rr = abs(tp - entry) / stopDist

            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("포지션 사이징 & 리스크 계산기", color = TradingColors.AccentBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seedInput,
                            onValueChange = { seedInput = it },
                            label = { Text("시드(${state.exchange.quoteCurrency})", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = riskPctInput,
                            onValueChange = { riskPctInput = it },
                            label = { Text("허용손실(%)", fontSize = 11.sp) },
                            modifier = Modifier.weight(0.7f),
                            singleLine = true
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = entryInput, onValueChange = { entryInput = it }, label = { Text("진입가", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = slInput, onValueChange = { slInput = it }, label = { Text("손절가", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = tpInput, onValueChange = { tpInput = it }, label = { Text("목표가", fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text(
                        text = "권장 수량: ${String.format("%.4f", sizeBtc)} BTC · 최대손실: ${PriceFormatter.formatCompactPrice(maxLoss, state.exchange.quoteCurrency)} · 손익비 1:${String.format("%.2f", rr)}",
                        color = TradingColors.Bullish,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = memoInput,
                        onValueChange = { memoInput = it },
                        label = { Text("투자 근거 메모", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            onAddJournal(entry > sl, entry, sl, tp, sizeBtc, memoInput.ifBlank { "Dangun 시그널 기반 계획" })
                            memoInput = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("투자 일지에 기록")
                    }
                }
            }
        }

        // 4. Trading Journal History
        item {
            Text("투자 일지 (${journalEntries.size}건)", color = TradingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        items(journalEntries, key = { it.id }) { item ->
            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (item.isLong) "LONG" else "SHORT"} · ${item.exchange.displayName} · ${String.format("%.4f", item.positionSizeBtc)} BTC",
                            color = if (item.isLong) TradingColors.Bullish else TradingColors.Bearish,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "진입 ${PriceFormatter.formatCompactPrice(item.entryPrice, item.exchange.quoteCurrency)} / 손절 ${PriceFormatter.formatCompactPrice(item.stopLoss, item.exchange.quoteCurrency)} / 목표 ${PriceFormatter.formatCompactPrice(item.targetPrice, item.exchange.quoteCurrency)}",
                            color = TradingColors.TextPrimary,
                            fontSize = 11.sp
                        )
                        Text(item.memo, color = TradingColors.TextSecondary, fontSize = 11.sp)
                    }
                    IconButton(onClick = { onDeleteJournal(item.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "삭제", tint = TradingColors.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(title: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = TradingColors.Surface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, color = TradingColors.TextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
