package com.bitcointracer.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class OverlayIndicatorType(val label: String) {
    SMA_20("SMA 20"),
    SMA_50("SMA 50"),
    SMA_200("SMA 200"),
    EMA_9("EMA 9"),
    EMA_21("EMA 21"),
    EMA_55("EMA 55"),
    WMA_20("WMA 20"),
    BOLLINGER_BANDS("볼린저밴드"),
    ICHIMOKU("일목균형표"),
    VWAP("VWAP"),
    PARABOLIC_SAR("SAR"),
    SUPERTREND("Supertrend"),
    VPVR("매물대(VPVR)")
}

@Serializable
enum class OscillatorIndicatorType(val label: String) {
    VOLUME("거래량"),
    RSI("RSI(14)"),
    MACD("MACD"),
    STOCHASTIC("Stoch"),
    STOCH_RSI("StochRSI"),
    ATR("ATR(14)"),
    ADX("ADX(14)"),
    OBV("OBV"),
    CVD("CVD(오더플로우)")
}

data class BollingerPoint(
    val upper: Double,
    val middle: Double,
    val lower: Double
)

data class IchimokuPoint(
    val tenkan: Double?,
    val kijun: Double?,
    val senkouA: Double?,
    val senkouB: Double?
)

data class SupertrendPoint(
    val value: Double,
    val isBullish: Boolean
)

data class MacdPoint(
    val macd: Double,
    val signal: Double,
    val histogram: Double
)

data class StochasticPoint(
    val k: Double,
    val d: Double
)

data class VolumeProfileBin(
    val priceLow: Double,
    val priceHigh: Double,
    val totalVolume: Double,
    val buyVolume: Double,
    val sellVolume: Double
) {
    val midPrice: Double get() = (priceLow + priceHigh) / 2.0
}

data class VolumeProfile(
    val bins: List<VolumeProfileBin>,
    val pocPrice: Double,
    val vahPrice: Double,
    val valPrice: Double
)

data class FootprintCell(
    val priceLevel: Double,
    val buyVolume: Double,
    val sellVolume: Double
) {
    val totalVolume: Double get() = buyVolume + sellVolume
    val delta: Double get() = buyVolume - sellVolume
}

data class FootprintBar(
    val timestamp: Long,
    val cells: List<FootprintCell>,
    val delta: Double,
    val totalVolume: Double,
    val pocPrice: Double
)

@Serializable
enum class PatternDirection(val label: String) {
    BULLISH("상승"),
    BEARISH("하락"),
    NEUTRAL("중립")
}

@Serializable
enum class PatternCategory(val label: String) {
    CANDLESTICK("캔들 패턴"),
    CHART_STRUCTURE("차트 구조"),
    HARMONIC("하모닉/파동"),
    ORDER_FLOW("오더플로우")
}

@Serializable
data class PatternPoint(
    val index: Int,
    val price: Double
)

@Serializable
data class PatternMatch(
    val id: String,
    val name: String,
    val koreanName: String,
    val category: PatternCategory,
    val direction: PatternDirection,
    val confidence: Int,
    val startIndex: Int,
    val endIndex: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val riskRewardRatio: Double,
    val invalidationPrice: Double,
    val description: String,
    val anchorPoints: List<PatternPoint> = emptyList()
)

@Serializable
enum class SignalBias(val label: String) {
    STRONG_BUY("강한 매수 우위"),
    BUY("매수 우위"),
    NEUTRAL_UNCERTAIN("관망 / 방향성 불확실"),
    SELL("매도 우위"),
    STRONG_SELL("강한 매도 우위")
}

@Serializable
data class SignalFactor(
    val category: String,
    val title: String,
    val detail: String,
    val weight: Int,
    val isBullish: Boolean
)

@Serializable
data class DangunSignal(
    val bias: SignalBias,
    val confidencePercent: Int,
    val bullishScore: Int,
    val bearishScore: Int,
    val invalidationPrice: Double,
    val invalidationReason: String,
    val uncertaintyNotice: String?,
    val summary: String,
    val factors: List<SignalFactor>,
    val topPattern: PatternMatch?,
    val detectedPatterns: List<PatternMatch>,
    val cvdDivergence: String? = null
)
