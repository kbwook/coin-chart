package com.bitcointracer.app.feature.widget

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bitcointracer.app.BitcoinTracerApp
import com.bitcointracer.app.data.MarketRepository
import com.bitcointracer.core.database.WidgetSnapshotData
import com.bitcointracer.core.designsystem.PriceFormatter
import com.bitcointracer.domain.model.AlertConditionType
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class WidgetUpdateWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: MarketRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val snapshot = repository.refreshAndBuildWidgetSnapshot()
            WidgetUpdater.updateAllWidgets(appContext)
            evaluateAlerts(snapshot)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    private suspend fun evaluateAlerts(snap: WidgetSnapshotData) {
        val now = System.currentTimeMillis()
        val rules = repository.getEnabledAlertRules()
        val nm = appContext.getSystemService(NotificationManager::class.java)

        rules.forEach { rule ->
            // Cooldown 30 minutes per rule
            if (now - rule.lastTriggeredAt < 1_800_000L) return@forEach
            val triggered = when (rule.conditionType) {
                AlertConditionType.PRICE_ABOVE -> snap.price >= rule.threshold
                AlertConditionType.PRICE_BELOW -> snap.price <= rule.threshold
                AlertConditionType.RSI_OVERBOUGHT -> snap.rsi14 >= rule.threshold.coerceAtLeast(65.0)
                AlertConditionType.RSI_OVERSOLD -> snap.rsi14 <= rule.threshold.coerceAtMost(35.0)
                AlertConditionType.DANGUN_PATTERN -> snap.topPatternName != "감지된 패턴 없음"
                AlertConditionType.INVALIDATION_BREACH -> snap.price <= rule.threshold
                else -> false
            }
            if (triggered) {
                val n = NotificationCompat.Builder(appContext, BitcoinTracerApp.CHANNEL_ALERTS)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Bitcoin Tracer 알림: ${rule.conditionType.label}")
                    .setContentText(
                        "${PriceFormatter.formatPrice(snap.price, snap.exchange.quoteCurrency)} · ${rule.message}"
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
                nm.notify(rule.id.toInt() + 1000, n)
                repository.updateAlertRule(rule.copy(lastTriggeredAt = now))
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "bitcoin_tracer_widget_periodic"
    }
}
