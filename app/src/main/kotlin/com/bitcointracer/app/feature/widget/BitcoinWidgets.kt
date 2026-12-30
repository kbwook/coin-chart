package com.bitcointracer.app.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.bitcointracer.app.MainActivity
import com.bitcointracer.core.database.UserPreferencesRepository
import com.bitcointracer.core.database.WidgetSnapshotData
import com.bitcointracer.core.designsystem.PriceFormatter
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF0B0F17)
private val CardDark = Color(0xFF131926)
private val TextWhite = Color(0xFFF1F5F9)
private val TextSub = Color(0xFF94A3B8)
private val BullGreen = Color(0xFF10B981)
private val BearRed = Color(0xFFEF4444)
private val WarnAmber = Color(0xFFF59E0B)
private val AccentSky = Color(0xFF38BDF8)

private fun biasColor(code: String): Color = when (code) {
    "STRONG_BUY", "BUY" -> BullGreen
    "STRONG_SELL", "SELL" -> BearRed
    else -> WarnAmber
}

private fun formatTime(ts: Long): String {
    if (ts <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
}

class RefreshWidgetActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WorkManager.getInstance(context).enqueue(
            OneTimeWorkRequestBuilder<WidgetUpdateWorker>().build()
        )
    }
}

/** Widget 1: Compact Ticker (2x1) */
class CompactTickerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = UserPreferencesRepository(context).widgetSnapshot.first()
        provideContent { CompactTickerContent(snap) }
    }
}

@Composable
private fun CompactTickerContent(snap: WidgetSnapshotData) {
    val chgColor = if (snap.change24hPercent >= 0) BullGreen else BearRed
    val sigColor = biasColor(snap.signalBiasCode)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(BgDark)
            .cornerRadius(14.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "BTC · ${snap.exchange.displayName}",
                style = TextStyle(color = ColorProvider(TextSub), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "↻",
                style = TextStyle(color = ColorProvider(AccentSky), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetActionCallback>()).padding(4.dp)
            )
        }
        Text(
            text = PriceFormatter.formatPrice(snap.price, snap.exchange.quoteCurrency),
            style = TextStyle(color = ColorProvider(TextWhite), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        )
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = PriceFormatter.formatPercent(snap.change24hPercent),
                style = TextStyle(color = ColorProvider(chgColor), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = "김프 ${PriceFormatter.formatPercent(snap.kimchiPremiumPercent)}",
                style = TextStyle(color = ColorProvider(WarnAmber), fontSize = 10.sp)
            )
        }
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = "Dangun: ${snap.signalBiasLabel}",
            style = TextStyle(color = ColorProvider(sigColor), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        )
    }
}

/** Widget 2: Mini Chart & Dangun Pattern (4x2) */
class MiniChartWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = UserPreferencesRepository(context).widgetSnapshot.first()
        val bmp = MiniChartBitmapRenderer.renderSparklineBitmap(
            prices = snap.sparklinePrices,
            invalidationPrice = snap.invalidationPrice,
            isBullish = snap.change24hPercent >= 0
        )
        provideContent { MiniChartContent(snap, bmp) }
    }
}

@Composable
private fun MiniChartContent(snap: WidgetSnapshotData, chartBitmap: android.graphics.Bitmap) {
    val chgColor = if (snap.change24hPercent >= 0) BullGreen else BearRed
    val sigColor = biasColor(snap.signalBiasCode)
    val quote = snap.exchange.quoteCurrency

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(BgDark)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(10.dp)
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "BTC ${snap.exchange.displayName} (${snap.timeframe.label})",
                style = TextStyle(color = ColorProvider(TextSub), fontSize = 11.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "${formatTime(snap.updatedAt)} ↻",
                style = TextStyle(color = ColorProvider(AccentSky), fontSize = 11.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetActionCallback>())
            )
        }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = PriceFormatter.formatPrice(snap.price, quote),
                style = TextStyle(color = ColorProvider(TextWhite), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = PriceFormatter.formatPercent(snap.change24hPercent),
                style = TextStyle(color = ColorProvider(chgColor), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = snap.signalBiasLabel,
                style = TextStyle(color = ColorProvider(sigColor), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        Image(
            provider = ImageProvider(chartBitmap),
            contentDescription = "BTC 미니 차트",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(62.dp).cornerRadius(8.dp)
        )
        Spacer(GlanceModifier.height(4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "패턴: ${snap.topPatternName}",
                style = TextStyle(color = ColorProvider(TextWhite), fontSize = 10.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "무효화 ${PriceFormatter.formatCompactPrice(snap.invalidationPrice, quote)}",
                style = TextStyle(color = ColorProvider(BearRed), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            )
        }
    }
}

/** Widget 3: Decision Dashboard (4x3) */
class DecisionDashboardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = UserPreferencesRepository(context).widgetSnapshot.first()
        val bmp = MiniChartBitmapRenderer.renderSparklineBitmap(
            prices = snap.sparklinePrices,
            invalidationPrice = snap.invalidationPrice,
            isBullish = snap.change24hPercent >= 0
        )
        provideContent { DecisionDashboardContent(snap, bmp) }
    }
}

@Composable
private fun DecisionDashboardContent(snap: WidgetSnapshotData, chartBitmap: android.graphics.Bitmap) {
    val sigColor = biasColor(snap.signalBiasCode)
    val chgColor = if (snap.change24hPercent >= 0) BullGreen else BearRed
    val quote = snap.exchange.quoteCurrency

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(BgDark)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(12.dp)
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Bitcoin Tracer · ${snap.exchange.displayName} ${snap.timeframe.label}",
                style = TextStyle(color = ColorProvider(AccentSky), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "${formatTime(snap.updatedAt)} ↻",
                style = TextStyle(color = ColorProvider(TextSub), fontSize = 11.sp),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetActionCallback>())
            )
        }
        Spacer(GlanceModifier.height(2.dp))
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = PriceFormatter.formatPrice(snap.price, quote),
                style = TextStyle(color = ColorProvider(TextWhite), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = PriceFormatter.formatPercent(snap.change24hPercent),
                style = TextStyle(color = ColorProvider(chgColor), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Image(
            provider = ImageProvider(chartBitmap),
            contentDescription = "BTC 대시보드 차트",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(70.dp).cornerRadius(8.dp)
        )
        Spacer(GlanceModifier.height(6.dp))
        Box(
            modifier = GlanceModifier.fillMaxWidth().background(CardDark).cornerRadius(8.dp).padding(8.dp)
        ) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Text(
                        text = "Dangun: ${snap.signalBiasLabel}",
                        style = TextStyle(color = ColorProvider(sigColor), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    Text(
                        text = "매수 ${snap.bullishScore}% / 매도 ${snap.bearishScore}%",
                        style = TextStyle(color = ColorProvider(TextWhite), fontSize = 10.sp)
                    )
                }
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = "패턴: ${snap.topPatternName} · 손절/무효화 ${PriceFormatter.formatCompactPrice(snap.invalidationPrice, quote)}",
                    style = TextStyle(color = ColorProvider(TextSub), fontSize = 10.sp)
                )
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "RSI ${String.format("%.1f", snap.rsi14)}",
                style = TextStyle(color = ColorProvider(TextWhite), fontSize = 10.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "공포탐욕 ${snap.fearGreedValue}",
                style = TextStyle(color = ColorProvider(WarnAmber), fontSize = 10.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "펀딩비 ${PriceFormatter.formatPercent(snap.fundingRatePercent)}",
                style = TextStyle(color = ColorProvider(BullGreen), fontSize = 10.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "김프 ${PriceFormatter.formatPercent(snap.kimchiPremiumPercent)}",
                style = TextStyle(color = ColorProvider(AccentSky), fontSize = 10.sp)
            )
        }
    }
}

class CompactTickerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactTickerWidget()
}

class MiniChartWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniChartWidget()
}

class DecisionDashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DecisionDashboardWidget()
}

object WidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        CompactTickerWidget().updateAll(context)
        MiniChartWidget().updateAll(context)
        DecisionDashboardWidget().updateAll(context)
    }
}
