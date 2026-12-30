package com.bitcointracer.app.feature.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bitcointracer.app.data.MarketRepository
import com.bitcointracer.core.network.MarketStreamEvent
import com.bitcointracer.domain.analysis.DangunSignalEngine
import com.bitcointracer.domain.analysis.FootprintAggregator
import com.bitcointracer.domain.analysis.TechnicalIndicators
import com.bitcointracer.domain.model.AlertConditionType
import com.bitcointracer.domain.model.AlertRule
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.ChartType
import com.bitcointracer.domain.model.DangunSignal
import com.bitcointracer.domain.model.DrawingObject
import com.bitcointracer.domain.model.DrawingToolType
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.FootprintBar
import com.bitcointracer.domain.model.JournalEntry
import com.bitcointracer.domain.model.MarketSentiment
import com.bitcointracer.domain.model.OrderBookSnapshot
import com.bitcointracer.domain.model.OscillatorIndicatorType
import com.bitcointracer.domain.model.OverlayIndicatorType
import com.bitcointracer.domain.model.PriceScaleMode
import com.bitcointracer.domain.model.TickerSnapshot
import com.bitcointracer.domain.model.Timeframe
import com.bitcointracer.domain.model.TradeTick
import com.bitcointracer.domain.model.VolumeProfile
import com.bitcointracer.domain.model.WidgetMonitoringMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ChartUiState(
    val exchange: Exchange = Exchange.UPBIT,
    val timeframe: Timeframe = Timeframe.H1,
    val secondaryTimeframe: Timeframe = Timeframe.H4,
    val isMtfSplitEnabled: Boolean = false,
    val chartType: ChartType = ChartType.CANDLESTICK,
    val scaleMode: PriceScaleMode = PriceScaleMode.LINEAR,
    val activeOverlays: Set<OverlayIndicatorType> = setOf(
        OverlayIndicatorType.EMA_9,
        OverlayIndicatorType.EMA_21,
        OverlayIndicatorType.VPVR
    ),
    val activeOscillators: List<OscillatorIndicatorType> = listOf(
        OscillatorIndicatorType.VOLUME,
        OscillatorIndicatorType.RSI,
        OscillatorIndicatorType.CVD
    ),
    val showDangunOverlays: Boolean = true,
    val activeDrawingTool: DrawingToolType = DrawingToolType.NONE,
    val drawings: List<DrawingObject> = emptyList(),
    val candles: List<Candle> = emptyList(),
    val secondaryCandles: List<Candle> = emptyList(),
    val ticker: TickerSnapshot? = null,
    val allTickers: Map<Exchange, TickerSnapshot> = emptyMap(),
    val orderBook: OrderBookSnapshot? = null,
    val recentTrades: List<TradeTick> = emptyList(),
    val sentiment: MarketSentiment = MarketSentiment(),
    val dangunSignal: DangunSignal? = null,
    val volumeProfile: VolumeProfile? = null,
    val footprintBars: List<FootprintBar> = emptyList(),
    val isLoading: Boolean = true,
    val isConnected: Boolean = false,
    val connectionMessage: String = "연결 중...",
    val monitoringMode: WidgetMonitoringMode = WidgetMonitoringMode.BATTERY_SAVER
)

@HiltViewModel
class ChartViewModel @Inject constructor(
    private val repository: MarketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChartUiState())
    val uiState: StateFlow<ChartUiState> = _uiState.asStateFlow()

    val alertRules: StateFlow<List<AlertRule>> = repository.observeAlertRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val journalEntries: StateFlow<List<JournalEntry>> = repository.observeJournalEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var streamJob: Job? = null
    private var drawingsJob: Job? = null

    init {
        viewModelScope.launch {
            repository.prefs.widgetMonitoringMode.collectLatest { mode ->
                _uiState.update { it.copy(monitoringMode = mode) }
            }
        }
        loadExchangeData(Exchange.UPBIT, Timeframe.H1)
    }

    fun selectExchange(exchange: Exchange) {
        if (exchange == _uiState.value.exchange) return
        viewModelScope.launch { repository.prefs.setExchange(exchange) }
        loadExchangeData(exchange, _uiState.value.timeframe)
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (timeframe == _uiState.value.timeframe) return
        viewModelScope.launch { repository.prefs.setTimeframe(timeframe) }
        loadExchangeData(_uiState.value.exchange, timeframe)
    }

    fun selectSecondaryTimeframe(timeframe: Timeframe) {
        _uiState.update { it.copy(secondaryTimeframe = timeframe) }
        if (_uiState.value.isMtfSplitEnabled) {
            viewModelScope.launch {
                val sec = repository.loadCandles(_uiState.value.exchange, timeframe, 120)
                _uiState.update { it.copy(secondaryCandles = sec) }
            }
        }
    }

    fun toggleMtfSplit() {
        val next = !_uiState.value.isMtfSplitEnabled
        _uiState.update { it.copy(isMtfSplitEnabled = next) }
        if (next && _uiState.value.secondaryCandles.isEmpty()) {
            viewModelScope.launch {
                val sec = repository.loadCandles(_uiState.value.exchange, _uiState.value.secondaryTimeframe, 120)
                _uiState.update { it.copy(secondaryCandles = sec) }
            }
        }
    }

    fun selectChartType(type: ChartType) = _uiState.update { it.copy(chartType = type) }
    fun selectScaleMode(mode: PriceScaleMode) = _uiState.update { it.copy(scaleMode = mode) }
    fun toggleDangunOverlays() = _uiState.update { it.copy(showDangunOverlays = !it.showDangunOverlays) }

    fun toggleOverlay(type: OverlayIndicatorType) {
        _uiState.update { state ->
            val next = if (type in state.activeOverlays) state.activeOverlays - type else state.activeOverlays + type
            state.copy(activeOverlays = next)
        }
    }

    fun toggleOscillator(type: OscillatorIndicatorType) {
        _uiState.update { state ->
            val next = if (type in state.activeOscillators) {
                state.activeOscillators - type
            } else {
                (state.activeOscillators + type).takeLast(3)
            }
            state.copy(activeOscillators = next)
        }
    }

    fun selectDrawingTool(tool: DrawingToolType) {
        _uiState.update { it.copy(activeDrawingTool = if (it.activeDrawingTool == tool) DrawingToolType.NONE else tool) }
    }

    fun addDrawing(
        type: DrawingToolType,
        startTime: Long,
        startPrice: Double,
        endTime: Long,
        endPrice: Double,
        label: String = ""
    ) {
        val state = _uiState.value
        val obj = DrawingObject(
            id = UUID.randomUUID().toString(),
            exchange = state.exchange,
            timeframe = state.timeframe,
            type = type,
            startTime = startTime,
            startPrice = startPrice,
            endTime = endTime,
            endPrice = endPrice,
            label = label
        )
        viewModelScope.launch {
            repository.saveDrawing(obj)
            _uiState.update { it.copy(activeDrawingTool = DrawingToolType.NONE) }
        }
    }

    fun clearAllDrawings() {
        val s = _uiState.value
        viewModelScope.launch { repository.clearDrawings(s.exchange, s.timeframe) }
    }

    fun refreshAll() {
        loadExchangeData(_uiState.value.exchange, _uiState.value.timeframe)
    }

    fun addAlertRule(conditionType: AlertConditionType, threshold: Double, message: String) {
        viewModelScope.launch {
            repository.addAlertRule(
                AlertRule(
                    exchange = _uiState.value.exchange,
                    conditionType = conditionType,
                    threshold = threshold,
                    enabled = true,
                    message = message.ifBlank { conditionType.label }
                )
            )
        }
    }

    fun toggleAlertRule(rule: AlertRule) {
        viewModelScope.launch { repository.updateAlertRule(rule.copy(enabled = !rule.enabled)) }
    }

    fun deleteAlertRule(id: Long) {
        viewModelScope.launch { repository.deleteAlertRule(id) }
    }

    fun addJournalEntry(
        isLong: Boolean,
        entryPrice: Double,
        stopLoss: Double,
        targetPrice: Double,
        sizeBtc: Double,
        memo: String
    ) {
        val s = _uiState.value
        viewModelScope.launch {
            repository.addJournalEntry(
                JournalEntry(
                    timestamp = System.currentTimeMillis(),
                    exchange = s.exchange,
                    isLong = isLong,
                    entryPrice = entryPrice,
                    stopLoss = stopLoss,
                    targetPrice = targetPrice,
                    positionSizeBtc = sizeBtc,
                    memo = memo,
                    dangunSummary = s.dangunSignal?.let { "${it.bias.label} (${it.bullishScore}:${it.bearishScore})" } ?: ""
                )
            )
        }
    }

    fun deleteJournalEntry(id: Long) {
        viewModelScope.launch { repository.deleteJournalEntry(id) }
    }

    fun setMonitoringMode(mode: WidgetMonitoringMode) {
        viewModelScope.launch { repository.setMonitoringMode(mode) }
    }

    private fun loadExchangeData(exchange: Exchange, timeframe: Timeframe) {
        _uiState.update { it.copy(exchange = exchange, timeframe = timeframe, isLoading = true) }

        drawingsJob?.cancel()
        drawingsJob = viewModelScope.launch {
            repository.observeDrawings(exchange, timeframe).collectLatest { list ->
                _uiState.update { it.copy(drawings = list) }
            }
        }

        viewModelScope.launch {
            val candles = repository.loadCandles(exchange, timeframe, 200)
            val secCandles = if (_uiState.value.isMtfSplitEnabled) {
                repository.loadCandles(exchange, _uiState.value.secondaryTimeframe, 120)
            } else emptyList()
            val allTickers = repository.fetchAllTickers()
            val orderBook = repository.fetchOrderBook(exchange)
            val trades = repository.fetchRecentTrades(exchange)
            val sentiment = repository.fetchSentiment(
                upbitKrw = allTickers[Exchange.UPBIT]?.price,
                binanceUsd = allTickers[Exchange.BINANCE]?.price
            )

            val signal = DangunSignalEngine.analyze(candles)
            val vpvr = TechnicalIndicators.volumeProfile(candles.takeLast(120))
            val footprints = FootprintAggregator.buildFootprintBars(
                candles = candles.takeLast(40),
                recentTrades = trades,
                timeframeMillis = timeframe.durationMillis
            )

            _uiState.update {
                it.copy(
                    candles = candles,
                    secondaryCandles = secCandles,
                    ticker = allTickers[exchange] ?: candles.lastOrNull()?.let { c ->
                        TickerSnapshot(exchange, c.close, 0.0, c.high, c.low, c.volume, c.timestamp)
                    },
                    allTickers = allTickers,
                    orderBook = orderBook,
                    recentTrades = trades,
                    sentiment = sentiment,
                    dangunSignal = signal,
                    volumeProfile = vpvr,
                    footprintBars = footprints,
                    isLoading = false
                )
            }
        }

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            repository.observeMarketStream(exchange).collect { event ->
                when (event) {
                    is MarketStreamEvent.ConnectionStatus -> {
                        _uiState.update {
                            it.copy(isConnected = event.connected, connectionMessage = event.message)
                        }
                    }
                    is MarketStreamEvent.TickerUpdate -> {
                        applyLivePrice(event.ticker)
                    }
                    is MarketStreamEvent.OrderBookUpdate -> {
                        _uiState.update { it.copy(orderBook = event.orderBook) }
                    }
                    is MarketStreamEvent.TradeUpdate -> {
                        _uiState.update { state ->
                            val updatedTrades = (listOf(event.trade) + state.recentTrades).take(100)
                            val updatedCandles = updateLastCandleWithTrade(state.candles, event.trade, state.timeframe)
                            state.copy(
                                recentTrades = updatedTrades,
                                candles = updatedCandles
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applyLivePrice(ticker: TickerSnapshot) {
        _uiState.update { state ->
            val updatedCandles = if (state.candles.isNotEmpty()) {
                val last = state.candles.last()
                val updatedLast = last.copy(
                    close = ticker.price,
                    high = maxOf(last.high, ticker.price),
                    low = minOf(last.low, ticker.price)
                )
                state.candles.dropLast(1) + updatedLast
            } else state.candles

            val updatedMap = state.allTickers.toMutableMap().apply { put(ticker.exchange, ticker) }
            state.copy(
                ticker = ticker,
                allTickers = updatedMap,
                candles = updatedCandles
            )
        }
    }

    private fun updateLastCandleWithTrade(
        candles: List<Candle>,
        trade: TradeTick,
        timeframe: Timeframe
    ): List<Candle> {
        if (candles.isEmpty()) return candles
        val last = candles.last()
        val bucketTs = (trade.timestamp / timeframe.durationMillis) * timeframe.durationMillis
        return if (bucketTs > last.timestamp) {
            val newBar = Candle(
                timestamp = bucketTs,
                open = trade.price,
                high = trade.price,
                low = trade.price,
                close = trade.price,
                volume = trade.quantity,
                buyVolume = if (trade.isBuy) trade.quantity else 0.0,
                sellVolume = if (!trade.isBuy) trade.quantity else 0.0
            )
            (candles + newBar).takeLast(250)
        } else {
            val updated = last.copy(
                high = maxOf(last.high, trade.price),
                low = minOf(last.low, trade.price),
                close = trade.price,
                volume = last.volume + trade.quantity,
                buyVolume = last.buyVolume + if (trade.isBuy) trade.quantity else 0.0,
                sellVolume = last.sellVolume + if (!trade.isBuy) trade.quantity else 0.0
            )
            candles.dropLast(1) + updated
        }
    }
}
