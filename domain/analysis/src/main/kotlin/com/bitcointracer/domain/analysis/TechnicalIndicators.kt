package com.bitcointracer.domain.analysis

import com.bitcointracer.domain.model.BollingerPoint
import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.IchimokuPoint
import com.bitcointracer.domain.model.MacdPoint
import com.bitcointracer.domain.model.StochasticPoint
import com.bitcointracer.domain.model.SupertrendPoint
import com.bitcointracer.domain.model.VolumeProfile
import com.bitcointracer.domain.model.VolumeProfileBin
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object TechnicalIndicators {

    fun heikinAshi(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val result = ArrayList<Candle>(candles.size)
        var prevOpen = (candles[0].open + candles[0].close) / 2.0
        var prevClose = (candles[0].open + candles[0].high + candles[0].low + candles[0].close) / 4.0
        for (i in candles.indices) {
            val c = candles[i]
            val haClose = (c.open + c.high + c.low + c.close) / 4.0
            val haOpen = if (i == 0) prevOpen else (prevOpen + prevClose) / 2.0
            val haHigh = maxOf(c.high, haOpen, haClose)
            val haLow = minOf(c.low, haOpen, haClose)
            result.add(c.copy(open = haOpen, high = haHigh, low = haLow, close = haClose))
            prevOpen = haOpen
            prevClose = haClose
        }
        return result
    }

    fun sma(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.isEmpty()) return emptyList()
        val out = MutableList<Double?>(values.size) { null }
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.size < period) return List(values.size) { null }
        val out = MutableList<Double?>(values.size) { null }
        val k = 2.0 / (period + 1)
        var prev = values.subList(0, period).average()
        out[period - 1] = prev
        for (i in period until values.size) {
            prev = (values[i] - prev) * k + prev
            out[i] = prev
        }
        return out
    }

    fun wma(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.size < period) return List(values.size) { null }
        val out = MutableList<Double?>(values.size) { null }
        val denom = period * (period + 1) / 2.0
        for (i in period - 1 until values.size) {
            var num = 0.0
            for (j in 0 until period) {
                num += values[i - period + 1 + j] * (j + 1)
            }
            out[i] = num / denom
        }
        return out
    }

    fun bollingerBands(
        candles: List<Candle>,
        period: Int = 20,
        stdDevMult: Double = 2.0
    ): List<BollingerPoint?> {
        val closes = candles.map { it.close }
        val mid = sma(closes, period)
        return candles.indices.map { i ->
            val m = mid[i] ?: return@map null
            var variance = 0.0
            for (j in i - period + 1..i) {
                variance += (closes[j] - m).pow(2)
            }
            val std = sqrt(variance / period)
            BollingerPoint(
                upper = m + stdDevMult * std,
                middle = m,
                lower = m - stdDevMult * std
            )
        }
    }

    fun ichimoku(candles: List<Candle>): List<IchimokuPoint> {
        fun midpoint(end: Int, len: Int): Double? {
            if (end < len - 1) return null
            var hi = Double.NEGATIVE_INFINITY
            var lo = Double.POSITIVE_INFINITY
            for (j in end - len + 1..end) {
                if (candles[j].high > hi) hi = candles[j].high
                if (candles[j].low < lo) lo = candles[j].low
            }
            return (hi + lo) / 2.0
        }
        return candles.indices.map { i ->
            val tenkan = midpoint(i, 9)
            val kijun = midpoint(i, 26)
            val senkouA = if (tenkan != null && kijun != null) (tenkan + kijun) / 2.0 else null
            val senkouB = midpoint(i, 52)
            IchimokuPoint(tenkan, kijun, senkouA, senkouB)
        }
    }

    fun vwap(candles: List<Candle>): List<Double?> {
        var cumPV = 0.0
        var cumVol = 0.0
        return candles.map { c ->
            val typical = (c.high + c.low + c.close) / 3.0
            cumPV += typical * c.volume
            cumVol += c.volume
            if (cumVol > 0.0) cumPV / cumVol else null
        }
    }

    fun parabolicSar(
        candles: List<Candle>,
        step: Double = 0.02,
        maxStep: Double = 0.2
    ): List<Double?> {
        if (candles.size < 2) return List(candles.size) { null }
        val out = MutableList<Double?>(candles.size) { null }
        var isLong = candles[1].close >= candles[0].close
        var af = step
        var ep = if (isLong) candles[0].high else candles[0].low
        var sar = if (isLong) candles[0].low else candles[0].high
        out[0] = sar
        for (i in 1 until candles.size) {
            val c = candles[i]
            sar += af * (ep - sar)
            if (isLong) {
                sar = min(sar, candles[i - 1].low)
                if (i >= 2) sar = min(sar, candles[i - 2].low)
                if (c.low < sar) {
                    isLong = false
                    sar = ep
                    ep = c.low
                    af = step
                } else if (c.high > ep) {
                    ep = c.high
                    af = min(af + step, maxStep)
                }
            } else {
                sar = max(sar, candles[i - 1].high)
                if (i >= 2) sar = max(sar, candles[i - 2].high)
                if (c.high > sar) {
                    isLong = true
                    sar = ep
                    ep = c.high
                    af = step
                } else if (c.low < ep) {
                    ep = c.low
                    af = min(af + step, maxStep)
                }
            }
            out[i] = sar
        }
        return out
    }

    fun atr(candles: List<Candle>, period: Int = 14): List<Double?> {
        if (candles.size < period + 1) return List(candles.size) { null }
        val tr = DoubleArray(candles.size)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until candles.size) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            tr[i] = maxOf(c.high - c.low, abs(c.high - prevClose), abs(c.low - prevClose))
        }
        val out = MutableList<Double?>(candles.size) { null }
        var avg = tr.slice(1..period).average()
        out[period] = avg
        for (i in period + 1 until candles.size) {
            avg = (avg * (period - 1) + tr[i]) / period
            out[i] = avg
        }
        return out
    }

    fun supertrend(
        candles: List<Candle>,
        period: Int = 10,
        multiplier: Double = 3.0
    ): List<SupertrendPoint?> {
        val atrList = atr(candles, period)
        val out = MutableList<SupertrendPoint?>(candles.size) { null }
        var prevUpper = 0.0
        var prevLower = 0.0
        var bullish = true

        for (i in candles.indices) {
            val a = atrList[i] ?: continue
            val c = candles[i]
            val hl2 = (c.high + c.low) / 2.0
            var upper = hl2 + multiplier * a
            var lower = hl2 - multiplier * a

            if (out[i - 1] != null) {
                val prevClose = candles[i - 1].close
                upper = if (upper < prevUpper || prevClose > prevUpper) upper else prevUpper
                lower = if (lower > prevLower || prevClose < prevLower) lower else prevLower
                bullish = when {
                    bullish && c.close < lower -> false
                    !bullish && c.close > upper -> true
                    else -> bullish
                }
            } else {
                bullish = c.close >= hl2
            }
            prevUpper = upper
            prevLower = lower
            out[i] = SupertrendPoint(if (bullish) lower else upper, bullish)
        }
        return out
    }

    fun rsi(candles: List<Candle>, period: Int = 14): List<Double?> {
        if (candles.size <= period) return List(candles.size) { null }
        val out = MutableList<Double?>(candles.size) { null }
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = candles[i].close - candles[i - 1].close
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in period + 1 until candles.size) {
            val diff = candles[i].close - candles[i - 1].close
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    fun macd(
        candles: List<Candle>,
        fast: Int = 12,
        slow: Int = 26,
        signalPeriod: Int = 9
    ): List<MacdPoint?> {
        val closes = candles.map { it.close }
        val fastEma = ema(closes, fast)
        val slowEma = ema(closes, slow)
        val macdLine = candles.indices.map { i ->
            val f = fastEma[i]
            val s = slowEma[i]
            if (f != null && s != null) f - s else null
        }
        val validStart = macdLine.indexOfFirst { it != null }
        if (validStart == -1) return List(candles.size) { null }
        val validValues = macdLine.subList(validStart, macdLine.size).map { it!! }
        val signalSub = ema(validValues, signalPeriod)
        return candles.indices.map { i ->
            if (i < validStart) return@map null
            val m = macdLine[i] ?: return@map null
            val sig = signalSub[i - validStart] ?: return@map null
            MacdPoint(macd = m, signal = sig, histogram = m - sig)
        }
    }

    fun stochastic(
        candles: List<Candle>,
        kPeriod: Int = 14,
        dPeriod: Int = 3
    ): List<StochasticPoint?> {
        if (candles.size < kPeriod) return List(candles.size) { null }
        val kList = MutableList<Double?>(candles.size) { null }
        for (i in kPeriod - 1 until candles.size) {
            var hi = Double.NEGATIVE_INFINITY
            var lo = Double.POSITIVE_INFINITY
            for (j in i - kPeriod + 1..i) {
                if (candles[j].high > hi) hi = candles[j].high
                if (candles[j].low < lo) lo = candles[j].low
            }
            val denom = (hi - lo).coerceAtLeast(1e-9)
            kList[i] = ((candles[i].close - lo) / denom) * 100.0
        }
        return candles.indices.map { i ->
            val k = kList[i] ?: return@map null
            val window = (max(0, i - dPeriod + 1)..i).mapNotNull { kList[it] }
            if (window.size < dPeriod) null else StochasticPoint(k = k, d = window.average())
        }
    }

    fun stochRsi(
        candles: List<Candle>,
        rsiPeriod: Int = 14,
        stochPeriod: Int = 14,
        dPeriod: Int = 3
    ): List<StochasticPoint?> {
        val rsiValues = rsi(candles, rsiPeriod)
        val kList = MutableList<Double?>(candles.size) { null }
        for (i in candles.indices) {
            val window = (max(0, i - stochPeriod + 1)..i).mapNotNull { rsiValues[it] }
            val current = rsiValues[i] ?: continue
            if (window.size < stochPeriod) continue
            val minR = window.min()
            val maxR = window.max()
            val denom = (maxR - minR).coerceAtLeast(1e-9)
            kList[i] = ((current - minR) / denom) * 100.0
        }
        return candles.indices.map { i ->
            val k = kList[i] ?: return@map null
            val window = (max(0, i - dPeriod + 1)..i).mapNotNull { kList[it] }
            if (window.size < dPeriod) null else StochasticPoint(k = k, d = window.average())
        }
    }

    fun adx(candles: List<Candle>, period: Int = 14): List<Double?> {
        if (candles.size < period * 2 + 1) return List(candles.size) { null }
        val tr = DoubleArray(candles.size)
        val plusDm = DoubleArray(candles.size)
        val minusDm = DoubleArray(candles.size)
        for (i in 1 until candles.size) {
            val c = candles[i]
            val p = candles[i - 1]
            tr[i] = maxOf(c.high - c.low, abs(c.high - p.close), abs(c.low - p.close))
            val up = c.high - p.high
            val down = p.low - c.low
            plusDm[i] = if (up > down && up > 0) up else 0.0
            minusDm[i] = if (down > up && down > 0) down else 0.0
        }
        val dx = MutableList<Double?>(candles.size) { null }
        var smTr = tr.slice(1..period).sum()
        var smPlus = plusDm.slice(1..period).sum()
        var smMinus = minusDm.slice(1..period).sum()
        for (i in period until candles.size) {
            if (i > period) {
                smTr = smTr - smTr / period + tr[i]
                smPlus = smPlus - smPlus / period + plusDm[i]
                smMinus = smMinus - smMinus / period + minusDm[i]
            }
            val pdi = if (smTr > 0) 100.0 * smPlus / smTr else 0.0
            val mdi = if (smTr > 0) 100.0 * smMinus / smTr else 0.0
            val sumDi = pdi + mdi
            dx[i] = if (sumDi > 0) 100.0 * abs(pdi - mdi) / sumDi else 0.0
        }
        val out = MutableList<Double?>(candles.size) { null }
        val firstAdxIdx = period * 2 - 1
        var adxVal = (period..firstAdxIdx).mapNotNull { dx[it] }.average()
        out[firstAdxIdx] = adxVal
        for (i in firstAdxIdx + 1 until candles.size) {
            val d = dx[i] ?: continue
            adxVal = (adxVal * (period - 1) + d) / period
            out[i] = adxVal
        }
        return out
    }

    fun obv(candles: List<Candle>): List<Double> {
        if (candles.isEmpty()) return emptyList()
        val out = ArrayList<Double>(candles.size)
        var acc = 0.0
        out.add(0.0)
        for (i in 1 until candles.size) {
            acc += when {
                candles[i].close > candles[i - 1].close -> candles[i].volume
                candles[i].close < candles[i - 1].close -> -candles[i].volume
                else -> 0.0
            }
            out.add(acc)
        }
        return out
    }

    fun cvd(candles: List<Candle>): List<Double> {
        var acc = 0.0
        return candles.map { c ->
            val buy = if (c.buyVolume > 0.0 || c.sellVolume > 0.0) c.buyVolume else {
                if (c.isBullish) c.volume * 0.62 else c.volume * 0.38
            }
            val sell = if (c.buyVolume > 0.0 || c.sellVolume > 0.0) c.sellVolume else {
                c.volume - buy
            }
            acc += (buy - sell)
            acc
        }
    }

    fun volumeProfile(candles: List<Candle>, binCount: Int = 24): VolumeProfile? {
        if (candles.isEmpty() || binCount <= 0) return null
        val minP = candles.minOf { it.low }
        val maxP = candles.maxOf { it.high }
        if (maxP <= minP) return null
        val step = (maxP - minP) / binCount
        val totals = DoubleArray(binCount)
        val buys = DoubleArray(binCount)
        val sells = DoubleArray(binCount)

        for (c in candles) {
            val startBin = ((c.low - minP) / step).toInt().coerceIn(0, binCount - 1)
            val endBin = ((c.high - minP) / step).toInt().coerceIn(0, binCount - 1)
            val span = (endBin - startBin + 1).coerceAtLeast(1)
            val buy = if (c.buyVolume > 0 || c.sellVolume > 0) c.buyVolume else if (c.isBullish) c.volume * 0.6 else c.volume * 0.4
            val sell = (c.volume - buy).coerceAtLeast(0.0)
            for (b in startBin..endBin) {
                totals[b] += c.volume / span
                buys[b] += buy / span
                sells[b] += sell / span
            }
        }

        val bins = (0 until binCount).map { i ->
            VolumeProfileBin(
                priceLow = minP + i * step,
                priceHigh = minP + (i + 1) * step,
                totalVolume = totals[i],
                buyVolume = buys[i],
                sellVolume = sells[i]
            )
        }
        val pocIdx = bins.indices.maxByOrNull { bins[it].totalVolume } ?: 0
        val totalVol = totals.sum().coerceAtLeast(1e-9)
        var accVol = totals[pocIdx]
        var lowIdx = pocIdx
        var highIdx = pocIdx
        while (accVol / totalVol < 0.70 && (lowIdx > 0 || highIdx < binCount - 1)) {
            val leftVol = if (lowIdx > 0) totals[lowIdx - 1] else -1.0
            val rightVol = if (highIdx < binCount - 1) totals[highIdx + 1] else -1.0
            if (rightVol >= leftVol && highIdx < binCount - 1) {
                highIdx++
                accVol += totals[highIdx]
            } else if (lowIdx > 0) {
                lowIdx--
                accVol += totals[lowIdx]
            } else {
                break
            }
        }

        return VolumeProfile(
            bins = bins,
            pocPrice = bins[pocIdx].midPrice,
            vahPrice = bins[highIdx].priceHigh,
            valPrice = bins[lowIdx].priceLow
        )
    }
}
