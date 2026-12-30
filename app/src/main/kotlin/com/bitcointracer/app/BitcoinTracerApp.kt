package com.bitcointracer.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bitcointracer.app.feature.widget.WidgetUpdateWorker
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class BitcoinTracerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        scheduleWidgetMonitoring()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "비트코인 스마트 알림",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "지정가, RSI, Dangun 패턴, 무효화 가격 이탈 및 고래 체결 알림"
        }
        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "실시간 위젯 모니터링",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "실시간 시세 및 Dangun 시그널 상단바/위젯 갱신"
        }
        nm.createNotificationChannels(listOf(alertChannel, monitorChannel))
    }

    private fun scheduleWidgetMonitoring() {
        val work = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            WidgetUpdateWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            work
        )
    }

    companion object {
        const val CHANNEL_ALERTS = "btc_smart_alerts"
        const val CHANNEL_MONITOR = "btc_realtime_monitor"
    }
}
