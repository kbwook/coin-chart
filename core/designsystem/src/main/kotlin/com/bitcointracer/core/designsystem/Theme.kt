package com.bitcointracer.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.text.DecimalFormat
import kotlin.math.abs

object TradingColors {
    val Background = Color(0xFF0B0F17)
    val Surface = Color(0xFF131926)
    val SurfaceElevated = Color(0xFF1C2436)
    val Border = Color(0xFF263148)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    // Korean / Crypto standard: Bullish Green/Emerald or Red option; using global pro emerald/coral
    val Bullish = Color(0xFF10B981)
    val BullishSoft = Color(0x3310B981)
    val Bearish = Color(0xFFEF4444)
    val BearishSoft = Color(0x33EF4444)
    val Neutral = Color(0xFFF59E0B)
    val NeutralSoft = Color(0x33F59E0B)

    val AccentBlue = Color(0xFF38BDF8)
    val AccentPurple = Color(0xFFA78BFA)
    val AccentAmber = Color(0xFFFBBF24)
    val AccentCyan = Color(0xFF22D3EE)
    val AccentPink = Color(0xFFF472B6)
}

private val DarkTradingColorScheme = darkColorScheme(
    primary = TradingColors.AccentBlue,
    onPrimary = Color(0xFF04131E),
    secondary = TradingColors.Bullish,
    onSecondary = Color(0xFF032217),
    tertiary = TradingColors.AccentPurple,
    background = TradingColors.Background,
    onBackground = TradingColors.TextPrimary,
    surface = TradingColors.Surface,
    onSurface = TradingColors.TextPrimary,
    surfaceVariant = TradingColors.SurfaceElevated,
    onSurfaceVariant = TradingColors.TextSecondary,
    outline = TradingColors.Border,
    error = TradingColors.Bearish
)

private val LightTradingColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF059669),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

@Composable
fun BitcoinTracerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkTradingColorScheme else LightTradingColorScheme,
        content = content
    )
}

object PriceFormatter {
    private val krwFormat = DecimalFormat("#,##0")
    private val usdFormat = DecimalFormat("#,##0.00")
    private val btcFormat = DecimalFormat("#,##0.0000")
    private val pctFormat = DecimalFormat("0.00")

    fun formatPrice(price: Double, quoteCurrency: String): String {
        if (price.isNaN() || price.isInfinite()) return "-"
        return when (quoteCurrency) {
            "KRW" -> "₩${krwFormat.format(price)}"
            else -> "$${usdFormat.format(price)}"
        }
    }

    fun formatCompactPrice(price: Double, quoteCurrency: String): String {
        if (price.isNaN() || price.isInfinite()) return "-"
        return when (quoteCurrency) {
            "KRW" -> {
                if (abs(price) >= 100_000_000) String.format("%.2f억", price / 100_000_000.0)
                else if (abs(price) >= 10_000) String.format("%,.0f만", price / 10_000.0)
                else krwFormat.format(price)
            }
            else -> {
                if (abs(price) >= 1_000) String.format("$%,.0f", price)
                else "$${usdFormat.format(price)}"
            }
        }
    }

    fun formatPercent(value: Double): String {
        val sign = if (value > 0) "+" else ""
        return "$sign${pctFormat.format(value)}%"
    }

    fun formatVolume(volume: Double): String = when {
        abs(volume) >= 1_000_000 -> String.format("%.2fM", volume / 1_000_000.0)
        abs(volume) >= 1_000 -> String.format("%.2fK", volume / 1_000.0)
        else -> btcFormat.format(volume)
    }
}
