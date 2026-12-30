package com.bitcointracer.app.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.bitcointracer.app.data.MarketRepository
import com.bitcointracer.core.designsystem.BitcoinTracerTheme
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.Timeframe
import com.bitcointracer.domain.model.WidgetMonitoringMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class WidgetConfigureActivity : ComponentActivity() {

    @Inject lateinit var repository: MarketRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContent {
            BitcoinTracerTheme(darkTheme = true) {
                var selectedEx by remember { mutableStateOf(Exchange.UPBIT) }
                var selectedTf by remember { mutableStateOf(Timeframe.H1) }
                var selectedMode by remember { mutableStateOf(WidgetMonitoringMode.BATTERY_SAVER) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TradingColors.Background)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("위젯 모니터링 설정", color = TradingColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("거래소 선택", color = TradingColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Exchange.entries.forEach { ex ->
                            FilterChip(
                                selected = selectedEx == ex,
                                onClick = { selectedEx = ex },
                                label = { Text(ex.displayName) }
                            )
                        }
                    }

                    Text("기준 타임프레임", color = TradingColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Timeframe.M15, Timeframe.H1, Timeframe.H4, Timeframe.D1).forEach { tf ->
                            FilterChip(
                                selected = selectedTf == tf,
                                onClick = { selectedTf = tf },
                                label = { Text(tf.label) }
                            )
                        }
                    }

                    Text("모니터링 갱신 방식", color = TradingColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    WidgetMonitoringMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            lifecycleScope.launch {
                                repository.prefs.setExchange(selectedEx)
                                repository.prefs.setTimeframe(selectedTf)
                                repository.setMonitoringMode(selectedMode)
                                repository.refreshAndBuildWidgetSnapshot(selectedEx, selectedTf)
                                WidgetUpdater.updateAllWidgets(applicationContext)
                                if (selectedMode == WidgetMonitoringMode.REALTIME_FOREGROUND) {
                                    RealtimeMonitorService.start(applicationContext)
                                } else {
                                    RealtimeMonitorService.stop(applicationContext)
                                }
                                val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                setResult(RESULT_OK, resultValue)
                                finish()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("위젯 추가 및 모니터링 시작")
                    }
                }
            }
        }
    }
}
