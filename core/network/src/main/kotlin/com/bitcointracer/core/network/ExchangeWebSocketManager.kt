package com.bitcointracer.core.network

import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.OrderBookLevel
import com.bitcointracer.domain.model.OrderBookSnapshot
import com.bitcointracer.domain.model.TickerSnapshot
import com.bitcointracer.domain.model.TradeTick
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface MarketStreamEvent {
    data class TickerUpdate(val ticker: TickerSnapshot) : MarketStreamEvent
    data class TradeUpdate(val trade: TradeTick) : MarketStreamEvent
    data class OrderBookUpdate(val orderBook: OrderBookSnapshot) : MarketStreamEvent
    data class ConnectionStatus(val connected: Boolean, val message: String = "") : MarketStreamEvent
}

@Singleton
class ExchangeWebSocketManager @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) {
    fun observeMarketStream(exchange: Exchange): Flow<MarketStreamEvent> = callbackFlow {
        var currentSocket: WebSocket? = null
        var closed = false

        val job = launch {
            var retryDelayMs = 1500L
            while (isActive && !closed) {
                val url = when (exchange) {
                    Exchange.UPBIT -> "wss://api.upbit.com/websocket/v1"
                    Exchange.BINANCE -> "wss://stream.binance.com:9443/stream?streams=btcusdt@ticker/btcusdt@aggTrade/btcusdt@depth10@1000ms"
                    Exchange.OKX -> "wss://ws.okx.com:8443/ws/v5/public"
                }

                val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
                val request = Request.Builder().url(url).build()

                currentSocket = client.newWebSocket(request, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        retryDelayMs = 1500L
                        trySend(MarketStreamEvent.ConnectionStatus(true, "${exchange.displayName} 실시간 연결됨"))
                        when (exchange) {
                            Exchange.UPBIT -> {
                                val ticket = UUID.randomUUID().toString()
                                val sub = """[{"ticket":"$ticket"},{"type":"ticker","codes":["KRW-BTC"]},{"type":"trade","codes":["KRW-BTC"]},{"type":"orderbook","codes":["KRW-BTC"]}]"""
                                webSocket.send(sub)
                            }
                            Exchange.OKX -> {
                                val sub = """{"op":"subscribe","args":[{"channel":"tickers","instId":"BTC-USDT"},{"channel":"trades","instId":"BTC-USDT"},{"channel":"books5","instId":"BTC-USDT"}]}"""
                                webSocket.send(sub)
                            }
                            Exchange.BINANCE -> Unit
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handlePayload(exchange, text) { trySend(it) }
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        handlePayload(exchange, bytes.utf8()) { trySend(it) }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        trySend(MarketStreamEvent.ConnectionStatus(false, t.message ?: "재연결 중..."))
                        latch.complete(Unit)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        trySend(MarketStreamEvent.ConnectionStatus(false, "연결 종료"))
                        latch.complete(Unit)
                    }
                })

                latch.await()
                if (!closed) {
                    delay(retryDelayMs)
                    retryDelayMs = (retryDelayMs * 2).coerceAtMost(15_000L)
                }
            }
        }

        awaitClose {
            closed = true
            currentSocket?.close(1000, "Flow closed")
            job.cancel()
        }
    }

    private fun handlePayload(
        exchange: Exchange,
        payload: String,
        emit: (MarketStreamEvent) -> Unit
    ) {
        runCatching {
            val root = json.parseToJsonElement(payload).jsonObject
            when (exchange) {
                Exchange.UPBIT -> {
                    when (root["type"]?.jsonPrimitive?.content) {
                        "ticker" -> emit(
                            MarketStreamEvent.TickerUpdate(
                                TickerSnapshot(
                                    exchange = Exchange.UPBIT,
                                    price = root["trade_price"]!!.jsonPrimitive.double,
                                    change24hPercent = root["signed_change_rate"]!!.jsonPrimitive.double * 100.0,
                                    high24h = root["high_price"]!!.jsonPrimitive.double,
                                    low24h = root["low_price"]!!.jsonPrimitive.double,
                                    volume24h = root["acc_trade_volume_24h"]!!.jsonPrimitive.double,
                                    timestamp = root["timestamp"]!!.jsonPrimitive.long
                                )
                            )
                        )
                        "trade" -> emit(
                            MarketStreamEvent.TradeUpdate(
                                TradeTick(
                                    id = root["sequential_id"]!!.jsonPrimitive.content,
                                    exchange = Exchange.UPBIT,
                                    price = root["trade_price"]!!.jsonPrimitive.double,
                                    quantity = root["trade_volume"]!!.jsonPrimitive.double,
                                    isBuy = root["ask_bid"]!!.jsonPrimitive.content == "BID",
                                    timestamp = root["timestamp"]!!.jsonPrimitive.long
                                )
                            )
                        )
                        "orderbook" -> {
                            val units = root["orderbook_units"]!!.jsonArray.take(15)
                            var cb = 0.0
                            var ca = 0.0
                            val bids = units.map {
                                val o = it.jsonObject
                                val q = o["bid_size"]!!.jsonPrimitive.double
                                cb += q
                                OrderBookLevel(o["bid_price"]!!.jsonPrimitive.double, q, cb)
                            }
                            val asks = units.map {
                                val o = it.jsonObject
                                val q = o["ask_size"]!!.jsonPrimitive.double
                                ca += q
                                OrderBookLevel(o["ask_price"]!!.jsonPrimitive.double, q, ca)
                            }
                            emit(
                                MarketStreamEvent.OrderBookUpdate(
                                    OrderBookSnapshot(Exchange.UPBIT, bids, asks, root["timestamp"]!!.jsonPrimitive.long)
                                )
                            )
                        }
                    }
                }

                Exchange.BINANCE -> {
                    val stream = root["stream"]?.jsonPrimitive?.content ?: return
                    val data = root["data"]?.jsonObject ?: return
                    when {
                        stream.endsWith("@ticker") -> emit(
                            MarketStreamEvent.TickerUpdate(
                                TickerSnapshot(
                                    exchange = Exchange.BINANCE,
                                    price = data["c"]!!.jsonPrimitive.double,
                                    change24hPercent = data["P"]!!.jsonPrimitive.double,
                                    high24h = data["h"]!!.jsonPrimitive.double,
                                    low24h = data["l"]!!.jsonPrimitive.double,
                                    volume24h = data["v"]!!.jsonPrimitive.double,
                                    timestamp = data["E"]!!.jsonPrimitive.long
                                )
                            )
                        )
                        stream.endsWith("@aggTrade") -> emit(
                            MarketStreamEvent.TradeUpdate(
                                TradeTick(
                                    id = data["a"]!!.jsonPrimitive.content,
                                    exchange = Exchange.BINANCE,
                                    price = data["p"]!!.jsonPrimitive.double,
                                    quantity = data["q"]!!.jsonPrimitive.double,
                                    isBuy = !(data["m"]!!.jsonPrimitive.content.toBoolean()),
                                    timestamp = data["T"]!!.jsonPrimitive.long
                                )
                            )
                        )
                        stream.contains("@depth") -> emit(
                            MarketStreamEvent.OrderBookUpdate(
                                OrderBookSnapshot(
                                    exchange = Exchange.BINANCE,
                                    bids = parseDepth(data["bids"]!!.jsonArray),
                                    asks = parseDepth(data["asks"]!!.jsonArray),
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        )
                    }
                }

                Exchange.OKX -> {
                    val arg = root["arg"]?.jsonObject ?: return
                    val channel = arg["channel"]?.jsonPrimitive?.content ?: return
                    val data = root["data"]?.jsonArray?.firstOrNull()?.jsonObject ?: return
                    when (channel) {
                        "tickers" -> {
                            val last = data["last"]!!.jsonPrimitive.double
                            val open24h = data["open24h"]!!.jsonPrimitive.double
                            val pct = if (open24h > 0) ((last - open24h) / open24h) * 100.0 else 0.0
                            emit(
                                MarketStreamEvent.TickerUpdate(
                                    TickerSnapshot(
                                        exchange = Exchange.OKX,
                                        price = last,
                                        change24hPercent = pct,
                                        high24h = data["high24h"]!!.jsonPrimitive.double,
                                        low24h = data["low24h"]!!.jsonPrimitive.double,
                                        volume24h = data["vol24h"]!!.jsonPrimitive.double,
                                        timestamp = data["ts"]!!.jsonPrimitive.longOrNull ?: System.currentTimeMillis()
                                    )
                                )
                            )
                        }
                        "trades" -> emit(
                            MarketStreamEvent.TradeUpdate(
                                TradeTick(
                                    id = data["tradeId"]!!.jsonPrimitive.content,
                                    exchange = Exchange.OKX,
                                    price = data["px"]!!.jsonPrimitive.double,
                                    quantity = data["sz"]!!.jsonPrimitive.double,
                                    isBuy = data["side"]!!.jsonPrimitive.content == "buy",
                                    timestamp = data["ts"]!!.jsonPrimitive.long
                                )
                            )
                        )
                        "books5" -> emit(
                            MarketStreamEvent.OrderBookUpdate(
                                OrderBookSnapshot(
                                    exchange = Exchange.OKX,
                                    bids = parseDepth(data["bids"]!!.jsonArray),
                                    asks = parseDepth(data["asks"]!!.jsonArray),
                                    timestamp = data["ts"]!!.jsonPrimitive.longOrNull ?: System.currentTimeMillis()
                                )
                            )
                        )
                    }
                }
            }
        }
    }

    private fun parseDepth(arr: JsonArray): List<OrderBookLevel> {
        var cum = 0.0
        return arr.map { elem ->
            val r = elem.jsonArray
            val p = r[0].jsonPrimitive.double
            val q = r[1].jsonPrimitive.double
            cum += q
            OrderBookLevel(p, q, cum)
        }
    }
}
