package com.bitcointracer.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DrawingToolType(val label: String) {
    NONE("선택"),
    TREND_LINE("추세선"),
    HORIZONTAL_LINE("수평선"),
    VERTICAL_LINE("수직선"),
    FIBONACCI("피보나치"),
    PARALLEL_CHANNEL("평행채널"),
    RECTANGLE("영역박스"),
    RULER("측정자"),
    LONG_POSITION("롱 R:R"),
    SHORT_POSITION("숏 R:R"),
    TEXT_NOTE("메모")
}

@Serializable
data class DrawingObject(
    val id: String,
    val exchange: Exchange,
    val timeframe: Timeframe,
    val type: DrawingToolType,
    val startTime: Long,
    val startPrice: Double,
    val endTime: Long,
    val endPrice: Double,
    val thirdPrice: Double? = null,
    val label: String = "",
    val colorArgb: Long = 0xFF38BDF8
)

@Serializable
enum class AlertConditionType(val label: String) {
    PRICE_ABOVE("지정가 돌파"),
    PRICE_BELOW("지정가 이탈"),
    RSI_OVERBOUGHT("RSI 과매수 (≥70)"),
    RSI_OVERSOLD("RSI 과매도 (≤30)"),
    MA_GOLDEN_CROSS("이평선 골든크로스"),
    MA_DEAD_CROSS("이평선 데드크로스"),
    DANGUN_PATTERN("Dangun 패턴 감지"),
    INVALIDATION_BREACH("무효화 가격 이탈"),
    WHALE_TRADE("고래 대량 체결")
}

@Serializable
data class AlertRule(
    val id: Long = 0L,
    val exchange: Exchange = Exchange.UPBIT,
    val conditionType: AlertConditionType,
    val threshold: Double,
    val enabled: Boolean = true,
    val message: String = "",
    val lastTriggeredAt: Long = 0L
)

@Serializable
data class JournalEntry(
    val id: Long = 0L,
    val timestamp: Long,
    val exchange: Exchange,
    val isLong: Boolean,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val positionSizeBtc: Double,
    val memo: String,
    val dangunSummary: String
)

@Serializable
enum class WidgetMonitoringMode(val label: String) {
    BATTERY_SAVER("절전 모니터링 (15분 + 화면켜짐)"),
    REALTIME_FOREGROUND("실시간 집중 모드 (WebSocket)")
}
