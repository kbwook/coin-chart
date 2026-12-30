package com.bitcointracer.domain.analysis

import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.SignalBias
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnalysisEngineTest {

    private fun generateTrendCandles(
        count: Int,
        startPrice: Double,
        stepPerBar: Double,
        buyRatio: Double
    ): List<Candle> {
        val list = mutableListOf<Candle>()
        var price = startPrice
        val baseTs = 1_700_000_000_000L
        for (i in 0 until count) {
            val open = price
            val close = price + stepPerBar
            val high = maxOf(open, close) + 120.0
            val low = minOf(open, close) - 120.0
            val vol = 25.0 + (i % 7) * 3.0
            list += Candle(
                timestamp = baseTs + i * 3_600_000L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol,
                buyVolume = vol * buyRatio,
                sellVolume = vol * (1.0 - buyRatio)
            )
            price = close
        }
        return list
    }

    @Test
    fun `technical indicators compute expected RSI, MACD, Bollinger, and VPVR`() {
        val uptrend = generateTrendCandles(80, 90_000.0, 220.0, 0.72)
        val rsi = TechnicalIndicators.rsi(uptrend, 14).last()
        val macd = TechnicalIndicators.macd(uptrend).last()
        val bb = TechnicalIndicators.bollingerBands(uptrend, 20).last()
        val vpvr = TechnicalIndicators.volumeProfile(uptrend, 20)

        assertNotNull(rsi)
        assertTrue(rsi!! > 65.0, "Strong uptrend RSI should be > 65, was $rsi")
        assertNotNull(macd)
        assertTrue(macd!!.macd > 0.0, "Uptrend MACD should be positive")
        assertNotNull(bb)
        assertTrue(bb!!.upper > bb.middle && bb.middle > bb.lower)
        assertNotNull(vpvr)
        assertTrue(vpvr!!.vahPrice >= vpvr.pocPrice && vpvr.pocPrice >= vpvr.valPrice)
    }

    @Test
    fun `dangun signal engine outputs bullish bias with transparent factors and invalidation price`() {
        val uptrend = generateTrendCandles(90, 85_000.0, 250.0, 0.74)
        val signal = DangunSignalEngine.analyze(uptrend)

        assertTrue(
            signal.bias == SignalBias.STRONG_BUY || signal.bias == SignalBias.BUY,
            "Expected BUY/STRONG_BUY in strong uptrend, got ${signal.bias}"
        )
        assertTrue(signal.bullishScore > signal.bearishScore)
        assertTrue(signal.factors.isNotEmpty())
        assertTrue(signal.invalidationPrice < uptrend.last().close)
    }

    @Test
    fun `dangun signal engine reports neutral uncertain in choppy sideways market`() {
        val baseTs = 1_700_000_000_000L
        val choppy = (0 until 80).map { i ->
            val swing = if (i % 2 == 0) 150.0 else -150.0
            val open = 95_000.0 + swing
            val close = 95_000.0 - swing
            Candle(
                timestamp = baseTs + i * 3_600_000L,
                open = open,
                high = 95_250.0,
                low = 94_750.0,
                close = close,
                volume = 20.0,
                buyVolume = 10.0,
                sellVolume = 10.0
            )
        }
        val signal = DangunSignalEngine.analyze(choppy)
        assertEquals(SignalBias.NEUTRAL_UNCERTAIN, signal.bias)
        assertNotNull(signal.uncertaintyNotice)
    }

    @Test
    fun `pattern scanner detects bullish engulfing with valid entry stopLoss and R R`() {
        val base = generateTrendCandles(35, 92_000.0, -100.0, 0.42).toMutableList()
        val prev = base.last()
        val engulfing = Candle(
            timestamp = prev.timestamp + 3_600_000L,
            open = prev.close - 50.0,
            high = prev.open + 350.0,
            low = prev.close - 80.0,
            close = prev.open + 300.0,
            volume = prev.volume * 2.1,
            buyVolume = prev.volume * 1.7,
            sellVolume = prev.volume * 0.4
        )
        base.add(engulfing)

        val patterns = PatternScanner.scanPatterns(base)
        assertTrue(patterns.any { it.name == "Bullish Engulfing" }, "Expected Bullish Engulfing in $patterns")
        val match = patterns.first { it.name == "Bullish Engulfing" }
        assertTrue(match.stopLoss < match.entryPrice)
        assertTrue(match.target1 > match.entryPrice)
        assertTrue(match.riskRewardRatio >= 1.0)
    }
}
