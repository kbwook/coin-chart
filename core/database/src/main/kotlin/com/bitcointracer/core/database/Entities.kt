package com.bitcointracer.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bitcointracer.domain.model.AlertConditionType
import com.bitcointracer.domain.model.AlertRule
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.DrawingObject
import com.bitcointracer.domain.model.DrawingToolType
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.JournalEntry
import com.bitcointracer.domain.model.Timeframe

@Entity(tableName = "candles", primaryKeys = ["exchange", "timeframe", "timestamp"])
data class CandleEntity(
    val exchange: String,
    val timeframe: String,
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val buyVolume: Double,
    val sellVolume: Double
) {
    fun toDomain() = Candle(timestamp, open, high, low, close, volume, buyVolume, sellVolume)

    companion object {
        fun fromDomain(exchange: Exchange, timeframe: Timeframe, c: Candle) = CandleEntity(
            exchange = exchange.name,
            timeframe = timeframe.name,
            timestamp = c.timestamp,
            open = c.open,
            high = c.high,
            low = c.low,
            close = c.close,
            volume = c.volume,
            buyVolume = c.buyVolume,
            sellVolume = c.sellVolume
        )
    }
}

@Entity(tableName = "drawings")
data class DrawingEntity(
    @PrimaryKey val id: String,
    val exchange: String,
    val timeframe: String,
    val type: String,
    val startTime: Long,
    val startPrice: Double,
    val endTime: Long,
    val endPrice: Double,
    val thirdPrice: Double?,
    val label: String,
    val colorArgb: Long
) {
    fun toDomain() = DrawingObject(
        id = id,
        exchange = Exchange.valueOf(exchange),
        timeframe = Timeframe.valueOf(timeframe),
        type = DrawingToolType.valueOf(type),
        startTime = startTime,
        startPrice = startPrice,
        endTime = endTime,
        endPrice = endPrice,
        thirdPrice = thirdPrice,
        label = label,
        colorArgb = colorArgb
    )

    companion object {
        fun fromDomain(d: DrawingObject) = DrawingEntity(
            id = d.id,
            exchange = d.exchange.name,
            timeframe = d.timeframe.name,
            type = d.type.name,
            startTime = d.startTime,
            startPrice = d.startPrice,
            endTime = d.endTime,
            endPrice = d.endPrice,
            thirdPrice = d.thirdPrice,
            label = d.label,
            colorArgb = d.colorArgb
        )
    }
}

@Entity(tableName = "alert_rules")
data class AlertRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val exchange: String,
    val conditionType: String,
    val threshold: Double,
    val enabled: Boolean,
    val message: String,
    val lastTriggeredAt: Long
) {
    fun toDomain() = AlertRule(
        id = id,
        exchange = Exchange.valueOf(exchange),
        conditionType = AlertConditionType.valueOf(conditionType),
        threshold = threshold,
        enabled = enabled,
        message = message,
        lastTriggeredAt = lastTriggeredAt
    )

    companion object {
        fun fromDomain(a: AlertRule) = AlertRuleEntity(
            id = a.id,
            exchange = a.exchange.name,
            conditionType = a.conditionType.name,
            threshold = a.threshold,
            enabled = a.enabled,
            message = a.message,
            lastTriggeredAt = a.lastTriggeredAt
        )
    }
}

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val exchange: String,
    val isLong: Boolean,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val positionSizeBtc: Double,
    val memo: String,
    val dangunSummary: String
) {
    fun toDomain() = JournalEntry(
        id = id,
        timestamp = timestamp,
        exchange = Exchange.valueOf(exchange),
        isLong = isLong,
        entryPrice = entryPrice,
        stopLoss = stopLoss,
        targetPrice = targetPrice,
        positionSizeBtc = positionSizeBtc,
        memo = memo,
        dangunSummary = dangunSummary
    )

    companion object {
        fun fromDomain(j: JournalEntry) = JournalEntryEntity(
            id = j.id,
            timestamp = j.timestamp,
            exchange = j.exchange.name,
            isLong = j.isLong,
            entryPrice = j.entryPrice,
            stopLoss = j.stopLoss,
            targetPrice = j.targetPrice,
            positionSizeBtc = j.positionSizeBtc,
            memo = j.memo,
            dangunSummary = j.dangunSummary
        )
    }
}
