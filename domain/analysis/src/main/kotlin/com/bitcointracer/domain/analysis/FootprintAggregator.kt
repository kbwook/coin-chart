package com.bitcointracer.domain.analysis

import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.FootprintBar
import com.bitcointracer.domain.model.FootprintCell
import com.bitcointracer.domain.model.TradeTick
import kotlin.math.floor

object FootprintAggregator {

    fun buildFootprintBars(
        candles: List<Candle>,
        recentTrades: List<TradeTick>,
        timeframeMillis: Long,
        levelsPerCandle: Int = 6
    ): List<FootprintBar> {
        if (candles.isEmpty()) return emptyList()
        val tradesByBucket = recentTrades.groupBy { t ->
            (t.timestamp / timeframeMillis) * timeframeMillis
        }

        return candles.map { candle ->
            val bucketKey = (candle.timestamp / timeframeMillis) * timeframeMillis
            val ticks = tradesByBucket[bucketKey].orEmpty()
            val step = (candle.range / levelsPerCandle).coerceAtLeast(1e-6)

            val cells = if (ticks.size >= 4) {
                val map = linkedMapOf<Int, Pair<Double, Double>>()
                for (t in ticks) {
                    val idx = floor((t.price - candle.low) / step).toInt().coerceIn(0, levelsPerCandle - 1)
                    val cur = map[idx] ?: (0.0 to 0.0)
                    map[idx] = if (t.isBuy) (cur.first + t.quantity to cur.second)
                    else (cur.first to cur.second + t.quantity)
                }
                (0 until levelsPerCandle).map { idx ->
                    val (b, s) = map[idx] ?: (0.0 to 0.0)
                    FootprintCell(
                        priceLevel = candle.low + (idx + 0.5) * step,
                        buyVolume = b,
                        sellVolume = s
                    )
                }
            } else {
                synthesizeSubCandleCells(candle, levelsPerCandle)
            }

            val totalVol = cells.sumOf { it.totalVolume }
            val delta = cells.sumOf { it.delta }
            val poc = cells.maxByOrNull { it.totalVolume }?.priceLevel ?: candle.close
            FootprintBar(
                timestamp = candle.timestamp,
                cells = cells,
                delta = delta,
                totalVolume = totalVol,
                pocPrice = poc
            )
        }
    }

    private fun synthesizeSubCandleCells(candle: Candle, levels: Int): List<FootprintCell> {
        val step = (candle.range / levels).coerceAtLeast(1e-6)
        val totalBuy = if (candle.buyVolume > 0 || candle.sellVolume > 0) candle.buyVolume
        else if (candle.isBullish) candle.volume * 0.62 else candle.volume * 0.38
        val totalSell = (candle.volume - totalBuy).coerceAtLeast(0.0)

        val bodyLow = minOf(candle.open, candle.close)
        val bodyHigh = maxOf(candle.open, candle.close)
        val weights = DoubleArray(levels) { idx ->
            val p = candle.low + (idx + 0.5) * step
            if (p in bodyLow..bodyHigh) 2.2 else 0.7
        }
        val weightSum = weights.sum().coerceAtLeast(1e-9)

        return (0 until levels).map { idx ->
            val p = candle.low + (idx + 0.5) * step
            val w = weights[idx] / weightSum
            val posBias = (idx.toDouble() / (levels - 1).coerceAtLeast(1))
            val buyShare = if (candle.isBullish) 0.4 + 0.35 * posBias else 0.35 + 0.25 * (1.0 - posBias)
            val sellShare = 1.0 - buyShare
            val levelVol = (totalBuy + totalSell) * w
            FootprintCell(
                priceLevel = p,
                buyVolume = levelVol * buyShare,
                sellVolume = levelVol * sellShare
            )
        }
    }

    /**
     * Dangun Chart core order-flow signal:
     * Detects when price rises without matching buying pressure (Bearish CVD Divergence)
     * or falls while aggressive buying absorbs supply (Bullish CVD Divergence).
     */
    fun detectCvdDivergence(candles: List<Candle>, cvdSeries: List<Double>): String? {
        if (candles.size < 20 || cvdSeries.size != candles.size) return null
        val n = candles.size
        val recentStart = n - 8
        val prevStart = n - 18
        val prevEnd = n - 9

        val recentMaxPrice = candles.subList(recentStart, n).maxOf { it.high }
        val prevMaxPrice = candles.subList(prevStart, prevEnd).maxOf { it.high }
        val recentMaxCvd = cvdSeries.subList(recentStart, n).max()
        val prevMaxCvd = cvdSeries.subList(prevStart, prevEnd).max()

        if (recentMaxPrice > prevMaxPrice * 1.002 && recentMaxCvd < prevMaxCvd) {
            return "약세 CVD 다이버전스: 가격은 고점을 경신했으나 순매수 체결량(CVD)이 따라오지 못함"
        }

        val recentMinPrice = candles.subList(recentStart, n).minOf { it.low }
        val prevMinPrice = candles.subList(prevStart, prevEnd).minOf { it.low }
        val recentMinCvd = cvdSeries.subList(recentStart, n).min()
        val prevMinCvd = cvdSeries.subList(prevStart, prevEnd).min()

        if (recentMinPrice < prevMinPrice * 0.998 && recentMinCvd > prevMinCvd) {
            return "강세 CVD 다이버전스: 가격은 저점을 낮췄으나 하단에서 매수 체결 흡수(CVD 상승) 감지"
        }
        return null
    }
}
