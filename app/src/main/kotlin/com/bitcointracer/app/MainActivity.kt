package com.bitcointracer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.bitcointracer.app.feature.alerts.AlertsAndWidgetScreen
import com.bitcointracer.app.feature.chart.ChartScreen
import com.bitcointracer.app.feature.chart.ChartViewModel
import com.bitcointracer.app.feature.dangun.DangunAnalysisScreen
import com.bitcointracer.app.feature.market.MarketDashboardScreen
import com.bitcointracer.app.feature.widget.RealtimeMonitorService
import com.bitcointracer.app.feature.widget.WidgetUpdateWorker
import com.bitcointracer.core.designsystem.BitcoinTracerTheme
import com.bitcointracer.core.designsystem.TradingColors
import com.bitcointracer.domain.model.WidgetMonitoringMode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BitcoinTracerTheme(darkTheme = true) {
                BitcoinTracerRoot()
            }
        }
    }
}

@Composable
private fun BitcoinTracerRoot(
    viewModel: ChartViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val alertRules by viewModel.alertRules.collectAsStateWithLifecycle()
    val journalEntries by viewModel.journalEntries.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = TradingColors.Background,
        bottomBar = {
            NavigationBar(containerColor = TradingColors.Surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.CandlestickChart, contentDescription = "차트") },
                    label = { Text("차트", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AutoGraph, contentDescription = "Dangun") },
                    label = { Text("Dangun", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.QueryStats, contentDescription = "시장/일지") },
                    label = { Text("시장·일지", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.NotificationsActive, contentDescription = "위젯/알림") },
                    label = { Text("위젯·알림", fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> ChartScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenDangunTab = { selectedTab = 1 }
                )
                1 -> DangunAnalysisScreen(
                    state = state,
                    onRegisterInvalidationAlert = { cond, price, msg ->
                        viewModel.addAlertRule(cond, price, msg)
                        selectedTab = 3
                    }
                )
                2 -> MarketDashboardScreen(
                    state = state,
                    journalEntries = journalEntries,
                    onAddJournal = viewModel::addJournalEntry,
                    onDeleteJournal = viewModel::deleteJournalEntry
                )
                3 -> AlertsAndWidgetScreen(
                    state = state,
                    rules = alertRules,
                    onAddRule = viewModel::addAlertRule,
                    onToggleRule = viewModel::toggleAlertRule,
                    onDeleteRule = viewModel::deleteAlertRule,
                    onSelectMonitoringMode = { mode ->
                        viewModel.setMonitoringMode(mode)
                        if (mode == WidgetMonitoringMode.REALTIME_FOREGROUND) {
                            RealtimeMonitorService.start(context)
                        } else {
                            RealtimeMonitorService.stop(context)
                        }
                    },
                    onForceRefreshWidgets = {
                        WorkManager.getInstance(context).enqueue(
                            OneTimeWorkRequestBuilder<WidgetUpdateWorker>().build()
                        )
                    }
                )
            }
        }
    }
}
