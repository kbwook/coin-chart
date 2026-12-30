package com.bitcointracer.core.network

import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.MarketSentiment
import com.bitcointracer.domain.model.OrderBookLevel
import com.bitcointracer.domain.model.OrderBookSnapshot
import com.bitcointracer.domain.model.TickerSnapshot
import com.bitcointracer.domain.model.Timeframe
import com.bitcointracer.domain.model.TradeTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExchangeApiClient @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) {
    private suspend fun getBody(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BitcoinTracer-Android/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            response.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    suspend fun fetchCandles(
        exchange: Exchange,
        timeframe: Timeframe,
        limit: Int = 200
    ): List<Candle> = when (exchange) {
        Exchange.UPBIT -> fetchUpbitCandles(timeframe, limit)
        Exchange.BINANCE -> fetchBinanceCandles(timeframe, limit)
        Exchange.OKX -> fetchOkxCandles(timeframe, limit)
    }

    private suspend fun fetchUpbitCandles(timeframe: Timeframe, limit: Int): List<Candle> {
        val capped = limit.coerceIn(1, 200)
        val url = "https://api.upbit.com/v1/candles/${timeframe.upbitPath}?market=KRW-BTC&count=$capped"
        val array = json.parseToJsonElement(getBody(url)).jsonArray
        return array.map { elem ->
            val obj = elem.jsonObject
            val open = obj["opening_price"]!!.jsonPrimitive.double
            val high = obj["high_price"]!!.jsonPrimitive.double
            val low = obj["low_price"]!!.jsonPrimitive.double
            val close = obj["trade_price"]!!.jsonPrimitive.double
            val vol = obj["candle_acc_trade_volume"]!!.jsonPrimitive.double
            val ts = obj["timestamp"]!!.jsonPrimitive.long
            val buyRatio = estimateBuyRatio(open, high, low, close)
            Candle(
                timestamp = ts,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol,
                buyVolume = vol * buyRatio,
                sellVolume = vol * (1.0 - buyRatio)
            )
        }.reversed()
    }

    private suspend fun fetchBinanceCandles(timeframe: Timeframe, limit: Int): List<Candle> {
        val capped = limit.coerceIn(1, 500)
        val url = "https://api.binance.com/api/v3/klines?symbol=BTCUSDT&interval=${timeframe.binanceInterval}&limit=$capped"
        val array = json.parseToJsonElement(getBody(url)).jsonArray
        return array.map { elem ->
            val row = elem.jsonArray
            val ts = row[0].jsonPrimitive.long
            val open = row[1].jsonPrimitive.double
            val high = row[2].jsonPrimitive.double
            val low = row[3].jsonPrimitive.double
            val close = row[4].jsonPrimitive.double
            val vol = row[5].jsonPrimitive.double
            val takerBuyVol = row[9].jsonPrimitive.doubleOrNull ?: (vol * estimateBuyRatio(open, high, low, close))
            Candle(
                timestamp = ts,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol,
                buyVolume = takerBuyVol.coerceIn(0.0, vol),
                sellVolume = (vol - takerBuyVol).coerceAtLeast(0.0)
            )
        }
    }

    private suspend fun fetchOkxCandles(timeframe: Timeframe, limit: Int): List<Candle> {
        val capped = limit.coerceIn(1, 300)
        val url = "https://www.okx.com/api/v5/market/candles?instId=BTC-USDT&bar=${timeframe.okxBar}&limit=$capped"
        val root = json.parseToJsonElement(getBody(url)).jsonObject
        val data = root["data"]?.jsonArray ?: JsonArray(emptyList())
        return data.map { elem ->
            val row = elem.jsonArray
            val ts = row[0].jsonPrimitive.long
            val open = row[1].jsonPrimitive.double
            val high = row[2].jsonPrimitive.double
            val low = row[3].jsonPrimitive.double
            val close = row[4].jsonPrimitive.double
            val vol = row[5].jsonPrimitive.double
            val buyRatio = estimateBuyRatio(open, high, low, close)
            Candle(
                timestamp = ts,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol,
                buyVolume = vol * buyRatio,
                sellVolume = vol * (1.0 - buyRatio)
            )
        }.reversed()
    }

    suspend fun fetchTicker(exchange: Exchange): TickerSnapshot = when (exchange) {
        Exchange.UPBIT -> {
            val arr = json.parseToJsonElement(
                getBody("https://api.upbit.com/v1/ticker?markets=KRW-BTC")
            ).jsonArray
            val obj = arr.first().jsonObject
            TickerSnapshot(
                exchange = Exchange.UPBIT,
                price = obj["trade_price"]!!.jsonPrimitive.double,
                change24hPercent = (obj["signed_change_rate"]!!.jsonPrimitive.double) * 100.0,
                high24h = obj["high_price"]!!.jsonPrimitive.double,
                low24h = obj["low_price"]!!.jsonPrimitive.double,
                volume24h = obj["acc_trade_volume_24h"]!!.jsonPrimitive.double,
                timestamp = obj["timestamp"]!!.jsonPrimitive.long
            )
        }

        Exchange.BINANCE -> {
            val obj = json.parseToJsonElement(
                getBody("https://api.binance.com/api/v3/ticker/24hr?symbol=BTCUSDT")
            ).jsonObject
            TickerSnapshot(
                exchange = Exchange.BINANCE,
                price = obj["lastPrice"]!!.jsonPrimitive.double,
                change24hPercent = obj["priceChangePercent"]!!.jsonPrimitive.double,
                high24h = obj["highPrice"]!!.jsonPrimitive.double,
                low24h = obj["lowPrice"]!!.jsonPrimitive.double,
                volume24h = obj["volume"]!!.jsonPrimitive.double,
                timestamp = obj["closeTime"]!!.jsonPrimitive.longOrNull ?: System.currentTimeMillis()
            )
        }

        Exchange.OKX -> {
            val root = json.parseToJsonElement(
                getBody("https://www.okx.com/api/v5/market/ticker?instId=BTC-USDT")
            ).jsonObject
            val obj = root["data"]!!.jsonArray.first().jsonObject
            val last = obj["last"]!!.jsonPrimitive.double
            val open24h = obj["open24h"]!!.jsonPrimitive.double
            val pct = if (open24h > 0) ((last - open24h) / open24h) * 100.0 else 0.0
            TickerSnapshot(
                exchange = Exchange.OKX,
                price = last,
                change24hPercent = pct,
                high24h = obj["high24h"]!!.jsonPrimitive.double,
                low24h = obj["low24h"]!!.jsonPrimitive.double,
                volume24h = obj["vol24h"]!!.jsonPrimitive.double,
                timestamp = obj["ts"]!!.jsonPrimitive.longOrNull ?: System.currentTimeMillis()
            )
        }
    }

    suspend fun fetchOrderBook(exchange: Exchange, depth: Int = 15): OrderBookSnapshot = when (exchange) {
        Exchange.UPBIT -> {
            val arr = json.parseToJsonElement(
                getBody("https://api.upbit.com/v1/orderbook?markets=KRW-BTC")
            ).jsonArray
            val obj = arr.first().jsonObject
            val units = obj["orderbook_units"]!!.jsonArray.take(depth)
            var cumBid = 0.0
            var cumAsk = 0.0
            val bids = units.map { u ->
                val o = u.jsonObject
                val qty = o["bid_size"]!!.jsonPrimitive.double
                cumBid += qty
                OrderBookLevel(o["bid_price"]!!.jsonPrimitive.double, qty, cumBid)
            }
            val asks = units.map { u ->
                val o = u.jsonObject
                val qty = o["ask_size"]!!.jsonPrimitive.double
                cumAsk += qty
                OrderBookLevel(o["ask_price"]!!.jsonPrimitive.double, qty, cumAsk)
            }
            OrderBookSnapshot(Exchange.UPBIT, bids, asks, obj["timestamp"]!!.jsonPrimitive.long)
        }

        Exchange.BINANCE -> {
            val obj = json.parseToJsonElement(
                getBody("https://api.binance.com/api/v3/depth?symbol=BTCUSDT&limit=$depth")
            ).jsonObject
            OrderBookSnapshot(
                exchange = Exchange.BINANCE,
                bids = parseDepthArray(obj["bids"]!!.jsonArray),
                asks = parseDepthArray(obj["asks"]!!.jsonArray),
                timestamp = System.currentTimeMillis()
            )
        }

        Exchange.OKX -> {
            val root = json.parseToJsonElement(
                getBody("https://www.okx.com/api/v5/market/books?instId=BTC-USDT&sz=$depth")
            ).jsonObject
            val book = root["data"]!!.jsonArray.first().jsonObject
            OrderBookSnapshot(
                exchange = Exchange.OKX,
                bids = parseDepthArray(book["bids"]!!.jsonArray),
                asks = parseDepthArray(book["asks"]!!.jsonArray),
                timestamp = book["ts"]!!.jsonPrimitive.longOrNull ?: System.currentTimeMillis()
            )
        }
    }

    suspend fun fetchRecentTrades(exchange: Exchange, limit: Int = 80): List<TradeTick> = when (exchange) {
        Exchange.UPBIT -> {
            val arr = json.parseToJsonElement(
                getBody("https://api.upbit.com/v1/trades/ticks?market=KRW-BTC&count=$limit")
            ).jsonArray
            arr.map { elem ->
                val o = elem.jsonObject
                TradeTick(
                    id = o["sequential_id"]!!.jsonPrimitive.content,
                    exchange = Exchange.UPBIT,
                    price = o["trade_price"]!!.jsonPrimitive.double,
                    quantity = o["trade_volume"]!!.jsonPrimitive.double,
                    isBuy = o["ask_bid"]!!.jsonPrimitive.content == "BID",
                    timestamp = o["timestamp"]!!.jsonPrimitive.long
                )
            }
        }

        Exchange.BINANCE -> {
            val arr = json.parseToJsonElement(
                getBody("https://api.binance.com/api/v3/aggTrades?symbol=BTCUSDT&limit=$limit")
            ).jsonArray
            arr.map { elem ->
                val o = elem.jsonObject
                TradeTick(
                    id = o["a"]!!.jsonPrimitive.content,
                    exchange = Exchange.BINANCE,
                    price = o["p"]!!.jsonPrimitive.double,
                    quantity = o["q"]!!.jsonPrimitive.double,
                    isBuy = !(o["m"]!!.jsonPrimitive.content.toBoolean()),
                    timestamp = o["T"]!!.jsonPrimitive.long
                )
            }.reversed()
        }

        Exchange.OKX -> {
            val root = json.parseToJsonElement(
                getBody("https://www.okx.com/api/v5/market/trades?instId=BTC-USDT&limit=$limit")
            ).jsonObject
            val arr = root["data"]!!.jsonArray
            arr.map { elem ->
                val o = elem.jsonObject
                TradeTick(
                    id = o["tradeId"]!!.jsonPrimitive.content,
                    exchange = Exchange.OKX,
                    price = o["px"]!!.jsonPrimitive.double,
                    quantity = o["sz"]!!.jsonPrimitive.double,
                    isBuy = o["side"]!!.jsonPrimitive.content == "buy",
                    timestamp = o["ts"]!!.jsonPrimitive.long
                )
            }
        }
    }

    suspend fun fetchMarketSentiment(
        upbitKrwPrice: Double?,
        binanceUsdPrice: Double?
    ): MarketSentiment = coroutineScope {
        val fngDeferred = async {
            runCatching {
                val root = json.parseToJsonElement(getBody("https://api.alternative.me/fng/?limit=1")).jsonObject
                val item = root["data"]!!.jsonArray.first().jsonObject
                val v = item["value"]!!.jsonPrimitive.intOrNull ?: 50
                val label = item["value_classification"]!!.jsonPrimitive.content
                v to label
            }.getOrDefault(50 to "Neutral")
        }
        val fundingDeferred = async {
            runCatching {
                val obj = json.parseToJsonElement(
                    getBody("https://fapi.binance.com/fapi/v1/premiumIndex?symbol=BTCUSDT")
                ).jsonObject
                (obj["lastFundingRate"]!!.jsonPrimitive.double) * 100.0
            }.getOrDefault(0.01)
        }
        val oiDeferred = async {
            runCatching {
                val obj = json.parseToJsonElement(
                    getBody("https://fapi.binance.com/fapi/v1/openInterest?symbol=BTCUSDT")
                ).jsonObject
                obj["openInterest"]!!.jsonPrimitive.double
            }.getOrDefault(0.0)
        }
        val fxDeferred = async {
            runCatching {
                val obj = json.parseToJsonElement(
                    getBody("https://open.er-api.com/v6/latest/USD")
                ).jsonObject
                obj["rates"]!!.jsonObject["KRW"]!!.jsonPrimitive.double
            }.getOrDefault(1380.0)
        }

        val (fngVal, fngLabel) = fngDeferred.await()
        val funding = fundingDeferred.await()
        val oi = oiDeferred.await()
        val usdKrw = fxDeferred.await()

        val kimchi = if (upbitKrwPrice != null && binanceUsdPrice != null && binanceUsdPrice > 0 && usdKrw > 0) {
            ((upbitKrwPrice / (binanceUsdPrice * usdKrw)) - 1.0) * 100.0
        } else {
            0.0
        }

        MarketSentiment(
            fearGreedValue = fngVal,
            fearGreedLabel = fngLabel,
            fundingRatePercent = funding,
            openInterestBtc = oi,
            btcDominancePercent = 56.2,
            usdKrwRate = usdKrw,
            kimchiPremiumPercent = kimchi,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun parseDepthArray(array: JsonArray): List<OrderBookLevel> {
        var cumulative = 0.0
        return array.map { elem ->
            val row = elem.jsonArray
            val price = row[0].jsonPrimitive.double
            val qty = row[1].jsonPrimitive.double
            cumulative += qty
            OrderBookLevel(price, qty, cumulative)
        }
    }

    private fun estimateBuyRatio(open: Double, high: Double, low: Double, close: Double): Double {
        val range = (high - low).coerceAtLeast(1e-9)
        val pos = ((close - low) / range).coerceIn(0.15, 0.85)
        return if (close >= open) (0.5 + pos * 0.35).coerceIn(0.5, 0.88)
        else (0.5 - (1.0 - pos) * 0.35).coerceIn(0.12, 0.5)
    }
}
