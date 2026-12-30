package com.bitcointracer.app.feature.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.bitcointracer.domain.model.AlertConditionType
import com.bitcointracer.domain.model.AlertRule
import com.bitcointracer.domain.model.WidgetMonitoringMode

@Composable
fun AlertsAndWidgetScreen(
    state: ChartUiState,
    rules: List<AlertRule>,
    onAddRule: (AlertConditionType, Double, String) -> Unit,
    onToggleRule: (AlertRule) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onSelectMonitoringMode: (WidgetMonitoringMode) -> Unit,
    onForceRefreshWidgets: () -> Unit
) {
    var selectedCond by remember { mutableStateOf(AlertConditionType.PRICE_ABOVE) }
    val curPrice = state.ticker?.price ?: 100_000_000.0
    var thresholdText by remember(curPrice) { mutableStateOf(String.format("%.0f", curPrice)) }
    var msgText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TradingColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("위젯 지속 모니터링 & 스마트 알림", color = TradingColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        // 1. 2-Tier Widget Continuous Monitoring Controls
        item {
            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("홈 화면 위젯 지속 모니터링 모드", color = TradingColors.AccentBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "홈 화면에 2×1 시세 위젯, 4×2 미니차트·패턴 위젯, 4×3 의사결정 대시보드 위젯을 추가해 상시 모니터링할 수 있습니다.",
                        color = TradingColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    WidgetMonitoringMode.entries.forEach { mode ->
                        val active = state.monitoringMode == mode
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, color = TradingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (mode == WidgetMonitoringMode.BATTERY_SAVER)
                                        "WorkManager 15분 주기 + 화면 켜짐 시 즉시 갱신 (저전력)"
                                    else
                                        "상단 고정 알림 + WebSocket 3초 주기 실시간 위젯 갱신 (화면 꺼짐 시 자동 절전)",
                                    color = TradingColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = active,
                                onCheckedChange = { if (it) onSelectMonitoringMode(mode) }
                            )
                        }
                    }
                    Button(onClick = onForceRefreshWidgets, modifier = Modifier.fillMaxWidth()) {
                        Text("모든 위젯 지금 즉시 갱신")
                    }
                }
            }
        }

        // 2. Create Smart Alert
        item {
            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("새 스마트 알림 추가 (${state.exchange.displayName})", color = TradingColors.AccentAmber, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertConditionType.entries.forEach { cond ->
                            FilterChip(
                                selected = selectedCond == cond,
                                onClick = { selectedCond = cond },
                                label = { Text(cond.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it },
                        label = { Text("기준값 (가격 / RSI / 고래 BTC 수량)", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = msgText,
                        onValueChange = { msgText = it },
                        label = { Text("알림 메모 (선택)", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val v = thresholdText.toDoubleOrNull() ?: curPrice
                            onAddRule(selectedCond, v, msgText)
                            msgText = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("알림 규칙 저장")
                    }
                }
            }
        }

        // 3. Alert Rules List
        item {
            Text("등록된 알림 규칙 (${rules.size}개)", color = TradingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        items(rules, key = { it.id }) { rule ->
            Card(colors = CardDefaults.cardColors(containerColor = TradingColors.Surface), shape = RoundedCornerShape(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${rule.conditionType.label} (${rule.exchange.displayName})", color = TradingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "기준: ${PriceFormatter.formatCompactPrice(rule.threshold, rule.exchange.quoteCurrency)} · ${rule.message}",
                            color = TradingColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule) })
                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "삭제", tint = TradingColors.TextMuted)
                    }
                }
            }
        }
    }
}
