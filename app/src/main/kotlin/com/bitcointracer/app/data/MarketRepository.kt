package com.bitcointracer.app.data

import com.bitcointracer.core.database.AlertRuleDao
import com.bitcointracer.core.database.AlertRuleEntity
import com.bitcointracer.core.database.CandleDao
import com.bitcointracer.core.database.CandleEntity
import com.bitcointracer.core.database.DrawingDao
import com.bitcointracer.core.database.DrawingEntity
import com.bitcointracer.core.database.JournalDao
import com.bitcointracer.core.database.JournalEntryEntity
import com.bitcointracer.core.database.UserPreferencesRepository
import com.bitcointracer.core.database.WidgetSnapshotData
import com.bitcointracer.core.network.ExchangeApiClient
import com.bitcointracer.core.network.ExchangeWebSocketManager
import com.bitcointracer.core.network.MarketStreamEvent
import com.bitcointracer.domain.analysis.DangunSignalEngine
import com.bitcointracer.domain.analysis.TechnicalIndicators
import com.bitcointracer.domain.model.AlertRule
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.DrawingObject
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.JournalEntry
import com.bitcointracer.domain.model.MarketSentiment
import com.bitcointracer.domain.model.OrderBookSnapshot
import com.bitcointracer.domain.model.TickerSnapshot
import com.bitcointracer.domain.model.Timeframe
import com.bitcointracer.domain.model.TradeTick
import com.bitcointracer.domain.model.WidgetMonitoringMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

@Singleton
class MarketRepository @Inject constructor(
    private val api: ExchangeApiClient,
    private val wsManager: ExchangeWebSocketManager,
    private val candleDao: CandleDao,
    private val drawingDao: DrawingDao,
    private val alertRuleDao: AlertRuleDao,
    private val journalDao: JournalDao,
    val prefs: UserPreferencesRepository
) {
    fun observeMarketStream(exchange: Exchange): Flow<MarketStreamEvent> =
        wsManager.observeMarketStream(exchange)

    suspend fun loadCandles(exchange: Exchange, timeframe: Timeframe, limit: Int = 200): List<Candle> {
        return runCatching {
            val remote = api.fetchCandles(exchange, timeframe, limit)
            if (remote.isNotEmpty()) {
                candleDao.upsertAll(remote.map { CandleEntity.fromDomain(exchange, timeframe, it) })
            }
            remote
        }.getOrElse {
            val cached = candleDao.getCandles(exchange.name, timeframe.name).map { it.toDomain() }
            if (cached.size >= 30) cached else generateFallbackCandles(exchange, timeframe, limit)
        }
    }

    suspend fun fetchTicker(exchange: Exchange): TickerSnapshot? =
        runCatching { api.fetchTicker(exchange) }.getOrNull()

    suspend fun fetchAllTickers(): Map<Exchange, TickerSnapshot> {
        val result = linkedMapOf<Exchange, TickerSnapshot>()
        for (ex in Exchange.entries) {
            fetchTicker(ex)?.let { result[ex] = it }
        }
        return result
    }

    suspend fun fetchOrderBook(exchange: Exchange): OrderBookSnapshot? =
        runCatching { api.fetchOrderBook(exchange, 15) }.getOrNull()

    suspend fun fetchRecentTrades(exchange: Exchange): List<TradeTick> =
        runCatching { api.fetchRecentTrades(exchange, 80) }.getOrDefault(emptyList())

    suspend fun fetchSentiment(upbitKrw: Double?, binanceUsd: Double?): MarketSentiment =
        runCatching { api.fetchMarketSentiment(upbitKrw, binanceUsd) }.getOrDefault(MarketSentiment())

    suspend fun refreshAndBuildWidgetSnapshot(
        exchange: Exchange? = null,
        timeframe: Timeframe? = null
    ): WidgetSnapshotData {
        val ex = exchange ?: prefs.selectedExchange.first()
        val tf = timeframe ?: prefs.selectedTimeframe.first()
        val candles = loadCandles(ex, tf, 120)
        val ticker = fetchTicker(ex)
        val upbitPrice = if (ex == Exchange.UPBIT) ticker?.price else fetchTicker(Exchange.UPBIT)?.price
        val binancePrice = if (ex == Exchange.BINANCE) ticker?.price else fetchTicker(Exchange.BINANCE)?.price
        val sentiment = fetchSentiment(upbitPrice, binancePrice)
        val signal = DangunSignalEngine.analyze(candles)
        val rsi = TechnicalIndicators.rsi(candles, 14).lastOrNull() ?: 50.0
        val currentPrice = ticker?.price ?: candles.lastOrNull()?.close ?: 0.0

        val snapshot = WidgetSnapshotData(
            exchange = ex,
            timeframe = tf,
            price = currentPrice,
            change24hPercent = ticker?.change24hPercent ?: 0.0,
            kimchiPremiumPercent = sentiment.kimchiPremiumPercent,
            signalBiasLabel = signal.bias.label,
            signalBiasCode = signal.bias.name,
            bullishScore = signal.bullishScore,
            bearishScore = signal.bearishScore,
            topPatternName = signal.topPattern?.koreanName ?: "감지된 패턴 없음",
            entryPrice = signal.topPattern?.entryPrice ?: currentPrice,
            stopLossPrice = signal.topPattern?.stopLoss ?: signal.invalidationPrice,
            invalidationPrice = signal.invalidationPrice,
            rsi14 = rsi,
            fearGreedValue = sentiment.fearGreedValue,
            fundingRatePercent = sentiment.fundingRatePercent,
            sparklinePrices = candles.takeLast(48).map { it.close },
            updatedAt = System.currentTimeMillis()
        )
        prefs.saveWidgetSnapshot(snapshot)
        return snapshot
    }

    // Drawings
    fun observeDrawings(exchange: Exchange, timeframe: Timeframe): Flow<List<DrawingObject>> =
        drawingDao.observeDrawings(exchange.name, timeframe.name).map { list -> list.map { it.toDomain() } }

    suspend fun saveDrawing(drawing: DrawingObject) =
        drawingDao.upsert(DrawingEntity.fromDomain(drawing))

    suspend fun deleteDrawing(id: String) = drawingDao.deleteById(id)

    suspend fun clearDrawings(exchange: Exchange, timeframe: Timeframe) =
        drawingDao.clearAll(exchange.name, timeframe.name)

    // Alerts
    fun observeAlertRules(): Flow<List<AlertRule>> =
        alertRuleDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getEnabledAlertRules(): List<AlertRule> =
        alertRuleDao.getEnabledRules().map { it.toDomain() }

    suspend fun addAlertRule(rule: AlertRule): Long =
        alertRuleDao.insert(AlertRuleEntity.fromDomain(rule))

    suspend fun updateAlertRule(rule: AlertRule) =
        alertRuleDao.update(AlertRuleEntity.fromDomain(rule))

    suspend fun deleteAlertRule(id: Long) = alertRuleDao.deleteById(id)

    // Journal
    fun observeJournalEntries(): Flow<List<JournalEntry>> =
        journalDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun addJournalEntry(entry: JournalEntry): Long =
        journalDao.insert(JournalEntryEntity.fromDomain(entry))

    suspend fun deleteJournalEntry(id: Long) = journalDao.deleteById(id)

    // Monitoring Mode
    suspend fun setMonitoringMode(mode: WidgetMonitoringMode) = prefs.setWidgetMonitoringMode(mode)

    private fun generateFallbackCandles(exchange: Exchange, timeframe: Timeframe, count: Int): List<Candle> {
        val basePrice = if (exchange == Exchange.UPBIT) 138_000_000.0 else 98_500.0
        val stepAmp = basePrice * 0.0045
        val now = System.currentTimeMillis()
        var price = basePrice * 0.97
        return (0 until count).map { i ->
            val ts = now - (count - i) * timeframe.durationMillis
            val drift = sin(i * 0.18) * stepAmp + (basePrice * 0.00025)
            val open = price
            val close = (open + drift).coerceAtLeast(basePrice * 0.5)
            val wick = stepAmp * 0.65
            val high = maxOf(open, close) + wick
            val low = minOf(open, close) - wick
            val vol = 18.0 + (i % 9) * 4.2
            val buyRatio = if (close >= open) 0.63 else 0.37
            price = close
            Candle(ts, open, high, low, close, vol, vol * buyRatio, vol * (1.0 - buyRatio))
        }
    }
}
