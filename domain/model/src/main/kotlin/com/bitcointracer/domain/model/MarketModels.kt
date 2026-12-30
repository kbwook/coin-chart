package com.bitcointracer.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class Exchange(
    val displayName: String,
    val symbol: String,
    val quoteCurrency: String,
    val currencySymbol: String
) {
    UPBIT("Upbit", "KRW-BTC", "KRW", "₩"),
    BINANCE("Binance", "BTCUSDT", "USDT", "$"),
    OKX("OKX", "BTC-USDT", "USDT", "$")
}

@Serializable
enum class Timeframe(
    val label: String,
    val durationMillis: Long,
    val upbitPath: String,
    val binanceInterval: String,
    val okxBar: String
) {
    M1("1m", 60_000L, "minutes/1", "1m", "1m"),
    M3("3m", 180_000L, "minutes/3", "3m", "3m"),
    M5("5m", 300_000L, "minutes/5", "5m", "5m"),
    M15("15m", 900_000L, "minutes/15", "15m", "15m"),
    M30("30m", 1_800_000L, "minutes/30", "30m", "30m"),
    H1("1h", 3_600_000L, "minutes/60", "1h", "1H"),
    H4("4h", 14_400_000L, "minutes/240", "4h", "4H"),
    D1("1D", 86_400_000L, "days", "1d", "1D"),
    W1("1W", 604_800_000L, "weeks", "1w", "1W"),
    MN1("1M", 2_592_000_000L, "months", "1M", "1M")
}

@Serializable
enum class ChartType(val label: String) {
    CANDLESTICK("캔들"),
    HEIKIN_ASHI("하이킨아시"),
    LINE("라인"),
    AREA("영역"),
    OHLC_BAR("OHLC 바"),
    FOOTPRINT("풋프린트")
}

@Serializable
enum class PriceScaleMode(val label: String) {
    LINEAR("일반"),
    LOG("로그"),
    PERCENT("%")
}

@Serializable
data class Candle(
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val buyVolume: Double = 0.0,
    val sellVolume: Double = 0.0
) {
    val isBullish: Boolean get() = close >= open
    val bodySize: Double get() = kotlin.math.abs(close - open)
    val range: Double get() = (high - low).coerceAtLeast(1e-9)
    val upperShadow: Double get() = high - maxOf(open, close)
    val lowerShadow: Double get() = minOf(open, close) - low
}

@Serializable
data class TickerSnapshot(
    val exchange: Exchange,
    val price: Double,
    val change24hPercent: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val timestamp: Long
)

@Serializable
data class OrderBookLevel(
    val price: Double,
    val quantity: Double,
    val cumulative: Double = 0.0
)

@Serializable
data class OrderBookSnapshot(
    val exchange: Exchange,
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>,
    val timestamp: Long
)

@Serializable
data class TradeTick(
    val id: String,
    val exchange: Exchange,
    val price: Double,
    val quantity: Double,
    val isBuy: Boolean,
    val timestamp: Long
) {
    val notional: Double get() = price * quantity
}

@Serializable
data class MarketSentiment(
    val fearGreedValue: Int = 50,
    val fearGreedLabel: String = "Neutral",
    val fundingRatePercent: Double = 0.01,
    val openInterestBtc: Double = 0.0,
    val btcDominancePercent: Double = 55.0,
    val usdKrwRate: Double = 1380.0,
    val kimchiPremiumPercent: Double = 0.0,
    val updatedAt: Long = 0L
)
