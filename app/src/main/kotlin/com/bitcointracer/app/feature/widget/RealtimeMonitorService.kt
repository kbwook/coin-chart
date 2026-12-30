package com.bitcointracer.app.feature.widget

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bitcointracer.app.BitcoinTracerApp
import com.bitcointracer.app.MainActivity
import com.bitcointracer.app.data.MarketRepository
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.core.network.MarketStreamEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Tier-2 Real-time Continuous Monitoring Foreground Service:
 * Keeps WebSocket connected when user enables Real-time Mode, updates persistent notification
 * and home screen widgets every ~4 seconds while screen is ON, and auto-pauses when screen is OFF.
 */
@AndroidEntryPoint
class RealtimeMonitorService : Service() {

    @Inject lateinit var repository: MarketRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var streamJob: Job? = null
    private var isScreenOn: Boolean = true
    private var lastWidgetPushAt: Long = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    startStreaming()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    streamJob?.cancel()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildNotification("실시간 BTC 모니터링 연결 중..."))
        startStreaming()
        return START_STICKY
    }

    private fun startStreaming() {
        streamJob?.cancel()
        streamJob = scope.launch {
            val snapshot = repository.refreshAndBuildWidgetSnapshot()
            WidgetUpdater.updateAllWidgets(applicationContext)
            updateNotification(
                "${PriceFormatter.formatPrice(snapshot.price, snapshot.exchange.quoteCurrency)} (${PriceFormatter.formatPercent(snapshot.change24hPercent)}) · ${snapshot.signalBiasLabel}"
            )

            val ex = repository.prefs.selectedExchange.first()
            repository.observeMarketStream(ex).collect { event ->
                if (!isScreenOn) return@collect
                if (event is MarketStreamEvent.TickerUpdate) {
                    val now = System.currentTimeMillis()
                    if (now - lastWidgetPushAt >= 4_000L) {
                        lastWidgetPushAt = now
                        val current = repository.prefs.widgetSnapshot.first()
                        val updated = current.copy(
                            price = event.ticker.price,
                            change24hPercent = event.ticker.change24hPercent,
                            updatedAt = now
                        )
                        repository.prefs.saveWidgetSnapshot(updated)
                        WidgetUpdater.updateAllWidgets(applicationContext)
                        updateNotification(
                            "${PriceFormatter.formatPrice(updated.price, updated.exchange.quoteCurrency)} (${PriceFormatter.formatPercent(updated.change24hPercent)}) · ${updated.signalBiasLabel}"
                        )
                    }
                }
            }
        }
    }

    private fun buildNotification(content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, BitcoinTracerApp.CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Bitcoin Tracer 실시간 모니터링")
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification(content: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(content))
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 7701

        fun start(context: Context) {
            context.startForegroundService(Intent(context, RealtimeMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RealtimeMonitorService::class.java))
        }
    }
}
