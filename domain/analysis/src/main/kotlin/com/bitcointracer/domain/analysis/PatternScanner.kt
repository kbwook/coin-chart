package com.bitcointracer.domain.analysis

import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.PatternCategory
import com.bitcointracer.domain.model.PatternDirection
import com.bitcointracer.domain.model.PatternMatch
import com.bitcointracer.domain.model.PatternPoint
import kotlin.math.abs

object PatternScanner {

    fun scanPatterns(candles: List<Candle>): List<PatternMatch> {
        if (candles.size < 20) return emptyList()
        val atrSeries = TechnicalIndicators.atr(candles, 14)
        val atr = atrSeries.lastOrNull() ?: (candles.last().range * 1.2)
        val matches = mutableListOf<PatternMatch>()

        matches += scanCandlestickPatterns(candles, atr)
        matches += scanChartStructures(candles, atr)

        return matches
            .distinctBy { "${it.name}_${it.endIndex}" }
            .sortedByDescending { it.confidence }
            .take(8)
    }

    private fun scanCandlestickPatterns(candles: List<Candle>, atr: Double): List<PatternMatch> {
        val out = mutableListOf<PatternMatch>()
        val n = candles.size
        val lastIdx = n - 1
        val c0 = candles[lastIdx]
        val c1 = candles[lastIdx - 1]
        val c2 = candles[lastIdx - 2]

        val recentTrendUp = candles[lastIdx - 1].close > candles[maxOf(0, lastIdx - 10)].close
        val avgBody = candles.subList(maxOf(0, n - 14), n).map { it.bodySize }.average().coerceAtLeast(1e-6)

        // 1. Bullish Engulfing
        if (!c1.isBullish && c0.isBullish && c0.open <= c1.close && c0.close >= c1.open && c0.bodySize > avgBody * 0.9) {
            out += buildMatch(
                name = "Bullish Engulfing",
                koreanName = "상승 장악형",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BULLISH,
                confidence = if (!recentTrendUp) 82 else 71,
                startIndex = lastIdx - 1,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = minOf(c0.low, c1.low) - atr * 0.35,
                atr = atr,
                desc = "직전 음봉을 완전히 감싸는 강한 양봉 출현. 단기 매수세 역전 신호."
            )
        }

        // 2. Bearish Engulfing
        if (c1.isBullish && !c0.isBullish && c0.open >= c1.close && c0.close <= c1.open && c0.bodySize > avgBody * 0.9) {
            out += buildMatch(
                name = "Bearish Engulfing",
                koreanName = "하락 장악형",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BEARISH,
                confidence = if (recentTrendUp) 82 else 71,
                startIndex = lastIdx - 1,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = maxOf(c0.high, c1.high) + atr * 0.35,
                atr = atr,
                desc = "직전 양봉을 압도하는 음봉 출현. 고점 매도 압력 강화."
            )
        }

        // 3. Hammer / Pin Bar (Bullish)
        if (c0.lowerShadow >= c0.bodySize * 2.0 && c0.upperShadow <= c0.bodySize * 0.6 && c0.bodySize > 0) {
            out += buildMatch(
                name = "Bullish Hammer",
                koreanName = "망치형 (하단 핀바)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BULLISH,
                confidence = if (!recentTrendUp) 78 else 65,
                startIndex = lastIdx,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = c0.low - atr * 0.3,
                atr = atr,
                desc = "긴 아래꼬리로 하방 매도세를 강하게 흡수한 반등 패턴."
            )
        }

        // 4. Shooting Star (Bearish)
        if (c0.upperShadow >= c0.bodySize * 2.0 && c0.lowerShadow <= c0.bodySize * 0.6 && c0.bodySize > 0) {
            out += buildMatch(
                name = "Shooting Star",
                koreanName = "유성형 (상단 핀바)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BEARISH,
                confidence = if (recentTrendUp) 78 else 65,
                startIndex = lastIdx,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = c0.high + atr * 0.3,
                atr = atr,
                desc = "긴 위꼬리로 고점 저항과 차익실현 매물 출회 확인."
            )
        }

        // 5. Morning Star (3-bar Bullish Reversal)
        if (!c2.isBullish && c2.bodySize > avgBody * 0.8 &&
            c1.bodySize < avgBody * 0.5 &&
            c0.isBullish && c0.close > (c2.open + c2.close) / 2.0
        ) {
            out += buildMatch(
                name = "Morning Star",
                koreanName = "샛별형 (강세 반전)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BULLISH,
                confidence = 84,
                startIndex = lastIdx - 2,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = minOf(c0.low, c1.low, c2.low) - atr * 0.3,
                atr = atr,
                desc = "하락-도지/단봉-강한 양봉 3봉 조합으로 신뢰도 높은 바닥 반전 패턴."
            )
        }

        // 6. Evening Star (3-bar Bearish Reversal)
        if (c2.isBullish && c2.bodySize > avgBody * 0.8 &&
            c1.bodySize < avgBody * 0.5 &&
            !c0.isBullish && c0.close < (c2.open + c2.close) / 2.0
        ) {
            out += buildMatch(
                name = "Evening Star",
                koreanName = "석별형 (약세 반전)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BEARISH,
                confidence = 84,
                startIndex = lastIdx - 2,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = maxOf(c0.high, c1.high, c2.high) + atr * 0.3,
                atr = atr,
                desc = "상승-단봉-강한 음봉 3봉 조합으로 고점 추세 전환 시사."
            )
        }

        // 7. Three White Soldiers / Three Black Crows
        if (c2.isBullish && c1.isBullish && c0.isBullish &&
            c1.close > c2.close && c0.close > c1.close &&
            c0.bodySize > avgBody * 0.7 && c1.bodySize > avgBody * 0.7
        ) {
            out += buildMatch(
                name = "Three White Soldiers",
                koreanName = "적삼병 (연속 매수세)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BULLISH,
                confidence = 76,
                startIndex = lastIdx - 2,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = c2.low - atr * 0.3,
                atr = atr,
                desc = "3연속 양봉으로 강한 상승 모멘텀 지속 확인."
            )
        } else if (!c2.isBullish && !c1.isBullish && !c0.isBullish &&
            c1.close < c2.close && c0.close < c1.close &&
            c0.bodySize > avgBody * 0.7 && c1.bodySize > avgBody * 0.7
        ) {
            out += buildMatch(
                name = "Three Black Crows",
                koreanName = "흑삼병 (연속 매도세)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.BEARISH,
                confidence = 76,
                startIndex = lastIdx - 2,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = c2.high + atr * 0.3,
                atr = atr,
                desc = "3연속 음봉으로 매도 압력 확산."
            )
        }

        // 8. Doji Indecision
        if (c0.bodySize <= c0.range * 0.12) {
            out += buildMatch(
                name = "Doji Indecision",
                koreanName = "도지 (변곡/관망)",
                category = PatternCategory.CANDLESTICK,
                direction = PatternDirection.NEUTRAL,
                confidence = 62,
                startIndex = lastIdx,
                endIndex = lastIdx,
                entry = c0.close,
                stopLoss = c0.low - atr * 0.5,
                atr = atr,
                desc = "시가와 종가가 거의 일치하며 매수·매도 균형 상태. 다음 봉 방향성 확인 필요."
            )
        }

        return out
    }

    private fun scanChartStructures(candles: List<Candle>, atr: Double): List<PatternMatch> {
        val out = mutableListOf<PatternMatch>()
        val n = candles.size
        val windowStart = maxOf(0, n - 60)
        val swingHighs = findPivotHighs(candles, windowStart, n - 1, 3)
        val swingLows = findPivotLows(candles, windowStart, n - 1, 3)
        val last = candles.last()
        val lastIdx = n - 1

        // 1. Double Bottom (W-Bottom)
        if (swingLows.size >= 2) {
            val l2 = swingLows.last()
            val l1 = swingLows[swingLows.size - 2]
            val priceDiffRatio = abs(l2.price - l1.price) / l1.price.coerceAtLeast(1.0)
            if (l2.index - l1.index >= 4 && priceDiffRatio < 0.018) {
                val neckline = candles.subList(l1.index, l2.index + 1).maxOf { it.high }
                if (last.close >= neckline * 0.992) {
                    val height = (neckline - minOf(l1.price, l2.price)).coerceAtLeast(atr)
                    out += PatternMatch(
                        id = "double_bottom_$lastIdx",
                        name = "Double Bottom",
                        koreanName = "이중 바닥 (W 패턴)",
                        category = PatternCategory.CHART_STRUCTURE,
                        direction = PatternDirection.BULLISH,
                        confidence = if (last.close > neckline) 86 else 75,
                        startIndex = l1.index,
                        endIndex = lastIdx,
                        entryPrice = neckline,
                        stopLoss = minOf(l1.price, l2.price) - atr * 0.3,
                        target1 = neckline + height * 0.65,
                        target2 = neckline + height * 1.15,
                        riskRewardRatio = computeRR(neckline, minOf(l1.price, l2.price) - atr * 0.3, neckline + height),
                        invalidationPrice = minOf(l1.price, l2.price),
                        description = "유사 가격대에서 2회 지지 확인 후 넥라인(${formatSimple(neckline)}) 돌파 시도.",
                        anchorPoints = listOf(l1, PatternPoint((l1.index + l2.index) / 2, neckline), l2, PatternPoint(lastIdx, last.close))
                    )
                }
            }
        }

        // 2. Double Top (M-Top)
        if (swingHighs.size >= 2) {
            val h2 = swingHighs.last()
            val h1 = swingHighs[swingHighs.size - 2]
            val priceDiffRatio = abs(h2.price - h1.price) / h1.price.coerceAtLeast(1.0)
            if (h2.index - h1.index >= 4 && priceDiffRatio < 0.018) {
                val neckline = candles.subList(h1.index, h2.index + 1).minOf { it.low }
                if (last.close <= neckline * 1.008) {
                    val height = (maxOf(h1.price, h2.price) - neckline).coerceAtLeast(atr)
                    out += PatternMatch(
                        id = "double_top_$lastIdx",
                        name = "Double Top",
                        koreanName = "이중 천정 (M 패턴)",
                        category = PatternCategory.CHART_STRUCTURE,
                        direction = PatternDirection.BEARISH,
                        confidence = if (last.close < neckline) 86 else 75,
                        startIndex = h1.index,
                        endIndex = lastIdx,
                        entryPrice = neckline,
                        stopLoss = maxOf(h1.price, h2.price) + atr * 0.3,
                        target1 = neckline - height * 0.65,
                        target2 = neckline - height * 1.15,
                        riskRewardRatio = computeRR(neckline, maxOf(h1.price, h2.price) + atr * 0.3, neckline - height),
                        invalidationPrice = maxOf(h1.price, h2.price),
                        description = "고점 2회 저항 확인 후 넥라인(${formatSimple(neckline)}) 이탈 압력.",
                        anchorPoints = listOf(h1, PatternPoint((h1.index + h2.index) / 2, neckline), h2, PatternPoint(lastIdx, last.close))
                    )
                }
            }
        }

        // 3. Ascending / Descending / Symmetrical Triangle
        if (swingHighs.size >= 2 && swingLows.size >= 2) {
            val h1 = swingHighs[swingHighs.size - 2]
            val h2 = swingHighs.last()
            val l1 = swingLows[swingLows.size - 2]
            val l2 = swingLows.last()
            val highFlat = abs(h2.price - h1.price) / h1.price.coerceAtLeast(1.0) < 0.009
            val lowFlat = abs(l2.price - l1.price) / l1.price.coerceAtLeast(1.0) < 0.009
            val risingLows = l2.price > l1.price * 1.003
            val fallingHighs = h2.price < h1.price * 0.997

            when {
                highFlat && risingLows -> {
                    val res = maxOf(h1.price, h2.price)
                    val sl = l2.price - atr * 0.3
                    val span = (res - l1.price).coerceAtLeast(atr)
                    out += PatternMatch(
                        id = "asc_tri_$lastIdx",
                        name = "Ascending Triangle",
                        koreanName = "상승 삼각수렴",
                        category = PatternCategory.CHART_STRUCTURE,
                        direction = PatternDirection.BULLISH,
                        confidence = 80,
                        startIndex = minOf(h1.index, l1.index),
                        endIndex = lastIdx,
                        entryPrice = res,
                        stopLoss = sl,
                        target1 = res + span * 0.65,
                        target2 = res + span * 1.1,
                        riskRewardRatio = computeRR(res, sl, res + span),
                        invalidationPrice = l2.price,
                        description = "수평 저항선 아래에서 저점이 지속 상승하며 상방 돌파 에너지 축적.",
                        anchorPoints = listOf(l1, h1, l2, h2)
                    )
                }
                lowFlat && fallingHighs -> {
                    val sup = minOf(l1.price, l2.price)
                    val sl = h2.price + atr * 0.3
                    val span = (h1.price - sup).coerceAtLeast(atr)
                    out += PatternMatch(
                        id = "desc_tri_$lastIdx",
                        name = "Descending Triangle",
                        koreanName = "하락 삼각수렴",
                        category = PatternCategory.CHART_STRUCTURE,
                        direction = PatternDirection.BEARISH,
                        confidence = 80,
                        startIndex = minOf(h1.index, l1.index),
                        endIndex = lastIdx,
                        entryPrice = sup,
                        stopLoss = sl,
                        target1 = sup - span * 0.65,
                        target2 = sup - span * 1.1,
                        riskRewardRatio = computeRR(sup, sl, sup - span),
                        invalidationPrice = h2.price,
                        description = "수평 지지선 위에서 고점이 점차 낮아지며 하방 이탈 위험 증가.",
                        anchorPoints = listOf(h1, l1, h2, l2)
                    )
                }
                fallingHighs && risingLows -> {
                    val dir = if (last.close > (h2.price + l2.price) / 2.0) PatternDirection.BULLISH else PatternDirection.BEARISH
                    val sl = if (dir == PatternDirection.BULLISH) l2.price - atr * 0.3 else h2.price + atr * 0.3
                    val span = (h1.price - l1.price).coerceAtLeast(atr)
                    val t1 = if (dir == PatternDirection.BULLISH) last.close + span * 0.6 else last.close - span * 0.6
                    val t2 = if (dir == PatternDirection.BULLISH) last.close + span else last.close - span
                    out += PatternMatch(
                        id = "sym_tri_$lastIdx",
                        name = "Symmetrical Triangle",
                        koreanName = "대칭 삼각수렴",
                        category = PatternCategory.CHART_STRUCTURE,
                        direction = dir,
                        confidence = 73,
                        startIndex = minOf(h1.index, l1.index),
                        endIndex = lastIdx,
                        entryPrice = last.close,
                        stopLoss = sl,
                        target1 = t1,
                        target2 = t2,
                        riskRewardRatio = computeRR(last.close, sl, t2),
                        invalidationPrice = if (dir == PatternDirection.BULLISH) l2.price else h2.price,
                        description = "변동성 수렴 구간 진입. 상단/하단 추세선 돌파 방향 추종 전략 유효.",
                        anchorPoints = listOf(h1, l1, h2, l2)
                    )
                }
            }
        }

        // 4. Head & Shoulders / Inverse H&S
        if (swingHighs.size >= 3) {
            val left = swingHighs[swingHighs.size - 3]
            val head = swingHighs[swingHighs.size - 2]
            val right = swingHighs.last()
            val shouldersMatch = abs(left.price - right.price) / left.price.coerceAtLeast(1.0) < 0.025
            if (head.price > left.price * 1.006 && head.price > right.price * 1.006 && shouldersMatch) {
                val neckline = candles.subList(left.index, right.index + 1).minOf { it.low }
                val height = (head.price - neckline).coerceAtLeast(atr)
                out += PatternMatch(
                    id = "hs_$lastIdx",
                    name = "Head & Shoulders",
                    koreanName = "헤드앤숄더 (하락 반전)",
                    category = PatternCategory.CHART_STRUCTURE,
                    direction = PatternDirection.BEARISH,
                    confidence = 83,
                    startIndex = left.index,
                    endIndex = lastIdx,
                    entryPrice = neckline,
                    stopLoss = right.price + atr * 0.3,
                    target1 = neckline - height * 0.65,
                    target2 = neckline - height,
                    riskRewardRatio = computeRR(neckline, right.price + atr * 0.3, neckline - height),
                    invalidationPrice = right.price,
                    description = "좌우 어깨와 중앙 고점 형성. 넥라인 이탈 시 본격 하락 추세 전환 가능.",
                    anchorPoints = listOf(left, head, right)
                )
            }
        }

        if (swingLows.size >= 3) {
            val left = swingLows[swingLows.size - 3]
            val head = swingLows[swingLows.size - 2]
            val right = swingLows.last()
            val shouldersMatch = abs(left.price - right.price) / left.price.coerceAtLeast(1.0) < 0.025
            if (head.price < left.price * 0.994 && head.price < right.price * 0.994 && shouldersMatch) {
                val neckline = candles.subList(left.index, right.index + 1).maxOf { it.high }
                val height = (neckline - head.price).coerceAtLeast(atr)
                out += PatternMatch(
                    id = "ihs_$lastIdx",
                    name = "Inverse Head & Shoulders",
                    koreanName = "역헤드앤숄더 (상승 반전)",
                    category = PatternCategory.CHART_STRUCTURE,
                    direction = PatternDirection.BULLISH,
                    confidence = 83,
                    startIndex = left.index,
                    endIndex = lastIdx,
                    entryPrice = neckline,
                    stopLoss = right.price - atr * 0.3,
                    target1 = neckline + height * 0.65,
                    target2 = neckline + height,
                    riskRewardRatio = computeRR(neckline, right.price - atr * 0.3, neckline + height),
                    invalidationPrice = right.price,
                    description = "바닥 역헤드앤숄더 구조 완성. 넥라인 상향 돌파 시 강한 상승 목표치 제시.",
                    anchorPoints = listOf(left, head, right)
                )
            }
        }

        // 5. Support / Resistance Range Breakout
        val lookback = candles.subList(maxOf(0, n - 21), n - 1)
        val rangeHigh = lookback.maxOf { it.high }
        val rangeLow = lookback.minOf { it.low }
        if (last.close > rangeHigh) {
            out += buildMatch(
                name = "Resistance Breakout",
                koreanName = "20봉 저항선 상향 돌파",
                category = PatternCategory.CHART_STRUCTURE,
                direction = PatternDirection.BULLISH,
                confidence = 79,
                startIndex = n - 21,
                endIndex = lastIdx,
                entry = last.close,
                stopLoss = rangeHigh - atr * 0.8,
                atr = atr,
                desc = "최근 20봉 고점 저항대를 종가 기준 상향 돌파."
            )
        } else if (last.close < rangeLow) {
            out += buildMatch(
                name = "Support Breakdown",
                koreanName = "20봉 지지선 하향 이탈",
                category = PatternCategory.CHART_STRUCTURE,
                direction = PatternDirection.BEARISH,
                confidence = 79,
                startIndex = n - 21,
                endIndex = lastIdx,
                entry = last.close,
                stopLoss = rangeLow + atr * 0.8,
                atr = atr,
                desc = "최근 20봉 저점 지지대를 종가 기준 하향 이탈."
            )
        }

        return out
    }

    private fun buildMatch(
        name: String,
        koreanName: String,
        category: PatternCategory,
        direction: PatternDirection,
        confidence: Int,
        startIndex: Int,
        endIndex: Int,
        entry: Double,
        stopLoss: Double,
        atr: Double,
        desc: String
    ): PatternMatch {
        val risk = abs(entry - stopLoss).coerceAtLeast(atr * 0.5)
        val isBull = direction != PatternDirection.BEARISH
        val t1 = if (isBull) entry + risk * 1.5 else entry - risk * 1.5
        val t2 = if (isBull) entry + risk * 2.5 else entry - risk * 2.5
        return PatternMatch(
            id = "${name.lowercase().replace(' ', '_')}_$endIndex",
            name = name,
            koreanName = koreanName,
            category = category,
            direction = direction,
            confidence = confidence,
            startIndex = startIndex,
            endIndex = endIndex,
            entryPrice = entry,
            stopLoss = stopLoss,
            target1 = t1,
            target2 = t2,
            riskRewardRatio = computeRR(entry, stopLoss, t2),
            invalidationPrice = stopLoss,
            description = desc
        )
    }

    private fun computeRR(entry: Double, stopLoss: Double, target: Double): Double {
        val risk = abs(entry - stopLoss)
        if (risk <= 1e-9) return 1.5
        return (abs(target - entry) / risk).coerceIn(0.5, 10.0)
    }

    private fun findPivotHighs(candles: List<Candle>, start: Int, end: Int, radius: Int): List<PatternPoint> {
        val pts = mutableListOf<PatternPoint>()
        for (i in (start + radius)..(end - radius)) {
            val h = candles[i].high
            var isPeak = true
            for (j in (i - radius)..(i + radius)) {
                if (j != i && candles[j].high >= h) {
                    isPeak = false
                    break
                }
            }
            if (isPeak) pts += PatternPoint(i, h)
        }
        return pts
    }

    private fun findPivotLows(candles: List<Candle>, start: Int, end: Int, radius: Int): List<PatternPoint> {
        val pts = mutableListOf<PatternPoint>()
        for (i in (start + radius)..(end - radius)) {
            val l = candles[i].low
            var isTrough = true
            for (j in (i - radius)..(i + radius)) {
                if (j != i && candles[j].low <= l) {
                    isTrough = false
                    break
                }
            }
            if (isTrough) pts += PatternPoint(i, l)
        }
        return pts
    }

    private fun formatSimple(v: Double): String = String.format("%,.0f", v)
}
