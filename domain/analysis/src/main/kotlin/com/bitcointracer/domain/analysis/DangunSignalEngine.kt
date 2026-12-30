package com.bitcointracer.domain.analysis

import com.bitcointracer.domain.model.Candle
import com.bitcointracer.domain.model.DangunSignal
import com.bitcointracer.domain.model.PatternDirection
import com.bitcointracer.domain.model.SignalBias
import com.bitcointracer.domain.model.SignalFactor
import kotlin.math.abs

/**
 * Implements Dangun Chart's transparent decision-making engine:
 * 1. Line-by-line Bullish vs Bearish factor weighting
 * 2. Explicit Invalidation ("Wrong") price level
 * 3. Honesty on uncertainty (explicit Neutral/Choppy state when edge is unclear)
 */
object DangunSignalEngine {

    fun analyze(candles: List<Candle>): DangunSignal {
        if (candles.size < 30) {
            val lastPrice = candles.lastOrNull()?.close ?: 0.0
            return DangunSignal(
                bias = SignalBias.NEUTRAL_UNCERTAIN,
                confidencePercent = 0,
                bullishScore = 50,
                bearishScore = 50,
                invalidationPrice = lastPrice,
                invalidationReason = "분석을 위한 캔들 데이터가 부족합니다.",
                uncertaintyNotice = "최소 30개 이상의 캔들이 필요합니다.",
                summary = "데이터 수집 중",
                factors = emptyList(),
                topPattern = null,
                detectedPatterns = emptyList()
            )
        }

        val closes = candles.map { it.close }
        val last = candles.last()
        val ema9 = TechnicalIndicators.ema(closes, 9).lastOrNull()
        val ema21 = TechnicalIndicators.ema(closes, 21).lastOrNull()
        val ema55 = TechnicalIndicators.ema(closes, 55).lastOrNull()
        val rsi14 = TechnicalIndicators.rsi(candles, 14).lastOrNull() ?: 50.0
        val macd = TechnicalIndicators.macd(candles).lastOrNull()
        val supertrend = TechnicalIndicators.supertrend(candles).lastOrNull()
        val adx14 = TechnicalIndicators.adx(candles, 14).lastOrNull() ?: 20.0
        val atr14 = TechnicalIndicators.atr(candles, 14).lastOrNull() ?: (last.range * 1.5)
        val vpvr = TechnicalIndicators.volumeProfile(candles.takeLast(120))
        val cvdSeries = TechnicalIndicators.cvd(candles)
        val cvdDiv = FootprintAggregator.detectCvdDivergence(candles, cvdSeries)
        val patterns = PatternScanner.scanPatterns(candles)

        val factors = mutableListOf<SignalFactor>()

        // 1. Trend Alignment (EMA 9 / 21 / 55)
        if (ema9 != null && ema21 != null) {
            if (ema9 > ema21 && last.close > ema9) {
                factors += SignalFactor(
                    category = "추세",
                    title = "단기 이동평균 정배열",
                    detail = "현재가가 EMA9·EMA21 상단에 위치하여 단기 상승 추세 유지",
                    weight = 18,
                    isBullish = true
                )
            } else if (ema9 < ema21 && last.close < ema9) {
                factors += SignalFactor(
                    category = "추세",
                    title = "단기 이동평균 역배열",
                    detail = "현재가가 EMA9·EMA21 하단에 머물며 하락 압력 우세",
                    weight = 18,
                    isBullish = false
                )
            }
        }
        if (ema55 != null) {
            if (last.close > ema55) {
                factors += SignalFactor(
                    category = "추세",
                    title = "중기 추세선(EMA55) 상회",
                    detail = "중기 지지선 위에서 가격 방어 진행 중",
                    weight = 12,
                    isBullish = true
                )
            } else {
                factors += SignalFactor(
                    category = "추세",
                    title = "중기 추세선(EMA55) 하회",
                    detail = "중기 저항선 아래에서 반등 제한",
                    weight = 12,
                    isBullish = false
                )
            }
        }

        // 2. Supertrend
        if (supertrend != null) {
            factors += SignalFactor(
                category = "추세",
                title = if (supertrend.isBullish) "Supertrend 상승 전환 유지" else "Supertrend 하락 추세 유지",
                detail = if (supertrend.isBullish) "추세 하단 지지선 위에서 강세 흐름" else "추세 상단 저항선 아래에서 약세 흐름",
                weight = 14,
                isBullish = supertrend.isBullish
            )
        }

        // 3. Momentum (RSI + MACD)
        when {
            rsi14 <= 32.0 -> factors += SignalFactor(
                category = "모멘텀",
                title = "RSI 과매도 구간 (${String.format("%.1f", rsi14)})",
                detail = "단기 과매도 영역 진입으로 기술적 반등 가능성 확대",
                weight = 15,
                isBullish = true
            )
            rsi14 >= 68.0 -> factors += SignalFactor(
                category = "모멘텀",
                title = "RSI 과매수 경계 (${String.format("%.1f", rsi14)})",
                detail = "단기 과열 구간으로 차익실현 매물 출회 위험",
                weight = 15,
                isBullish = false
            )
            rsi14 > 53.0 -> factors += SignalFactor(
                category = "모멘텀",
                title = "RSI 매수 모멘텀 (${String.format("%.1f", rsi14)})",
                detail = "기준선 50 상회하며 매수 탄력 유지",
                weight = 9,
                isBullish = true
            )
            rsi14 < 47.0 -> factors += SignalFactor(
                category = "모멘텀",
                title = "RSI 매도 모멘텀 (${String.format("%.1f", rsi14)})",
                detail = "기준선 50 하회하며 매도 탄력 우세",
                weight = 9,
                isBullish = false
            )
        }

        if (macd != null) {
            val macdBull = macd.histogram > 0
            factors += SignalFactor(
                category = "모멘텀",
                title = if (macdBull) "MACD 히스토그램 양전환" else "MACD 히스토그램 음전환",
                detail = if (macdBull) "MACD선이 시그널선을 상회하여 상승 가속" else "MACD선이 시그널선을 하회하여 하방 압력",
                weight = 12,
                isBullish = macdBull
            )
        }

        // 4. VPVR Volume Concentration (Support/Resistance Stall Zones)
        if (vpvr != null) {
            if (last.close >= vpvr.pocPrice) {
                factors += SignalFactor(
                    category = "매물대",
                    title = "최대 매물대(POC) 상단 안착",
                    detail = "핵심 거래량 집중 구간(${String.format("%,.0f", vpvr.pocPrice)})이 하단 지지선으로 작용",
                    weight = 13,
                    isBullish = true
                )
            } else {
                factors += SignalFactor(
                    category = "매물대",
                    title = "최대 매물대(POC) 하단 저항",
                    detail = "상단 대량 매물대(${String.format("%,.0f", vpvr.pocPrice)})가 상승 시 저항 벽으로 작용",
                    weight = 13,
                    isBullish = false
                )
            }
        }

        // 5. Order-Flow / CVD
        val recentCvdSlope = cvdSeries.last() - cvdSeries[(cvdSeries.size - 6).coerceAtLeast(0)]
        val avgBarVol = candles.takeLast(10).map { it.volume }.average().coerceAtLeast(1e-6)
        if (abs(recentCvdSlope) > avgBarVol * 0.15) {
            factors += SignalFactor(
                category = "오더플로우",
                title = if (recentCvdSlope > 0) "순매수 체결(CVD) 유입 우세" else "순매도 체결(CVD) 출회 우세",
                detail = if (recentCvdSlope > 0) "최근 5봉 누적 시장가 매수세가 매도세를 압도" else "최근 5봉 누적 시장가 매도 압력이 지속",
                weight = 15,
                isBullish = recentCvdSlope > 0
            )
        }

        if (cvdDiv != null) {
            val isBullDiv = cvdDiv.startsWith("강세")
            factors += SignalFactor(
                category = "오더플로우",
                title = if (isBullDiv) "강세 CVD 다이버전스 감지" else "약세 CVD 다이버전스 경고",
                detail = cvdDiv,
                weight = 16,
                isBullish = isBullDiv
            )
        }

        // 6. Top Detected Chart Pattern
        val topPattern = patterns.firstOrNull()
        if (topPattern != null && topPattern.direction != PatternDirection.NEUTRAL) {
            val isBull = topPattern.direction == PatternDirection.BULLISH
            factors += SignalFactor(
                category = "패턴",
                title = "${topPattern.koreanName} 감지 (신뢰도 ${topPattern.confidence}%)",
                detail = topPattern.description,
                weight = (topPattern.confidence / 4).coerceIn(12, 22),
                isBullish = isBull
            )
        }

        val rawBull = factors.filter { it.isBullish }.sumOf { it.weight }
        val rawBear = factors.filter { !it.isBullish }.sumOf { it.weight }
        val total = (rawBull + rawBear).coerceAtLeast(1)
        val bullPct = (rawBull * 100) / total
        val bearPct = 100 - bullPct
        val diff = abs(bullPct - bearPct)

        val isChoppyOrUnclear = diff < 16 || adx14 < 15.0 || (adx14 < 19.0 && diff < 28)

        val bias = when {
            isChoppyOrUnclear -> SignalBias.NEUTRAL_UNCERTAIN
            bullPct >= 68 -> SignalBias.STRONG_BUY
            bullPct > 50 -> SignalBias.BUY
            bearPct >= 68 -> SignalBias.STRONG_SELL
            else -> SignalBias.SELL
        }

        val recentLow = candles.takeLast(12).minOf { it.low }
        val recentHigh = candles.takeLast(12).maxOf { it.high }

        val invalidationPrice = when {
            topPattern != null && topPattern.direction != PatternDirection.NEUTRAL -> topPattern.invalidationPrice
            bias == SignalBias.STRONG_BUY || bias == SignalBias.BUY -> recentLow - atr14 * 0.4
            bias == SignalBias.STRONG_SELL || bias == SignalBias.SELL -> recentHigh + atr14 * 0.4
            else -> recentLow - atr14 * 0.5
        }

        val invalidationReason = when (bias) {
            SignalBias.STRONG_BUY, SignalBias.BUY ->
                "이 가격 아래로 종가 이탈 시 상승 시나리오 무효 (손절 기준)"
            SignalBias.STRONG_SELL, SignalBias.SELL ->
                "이 가격 위로 종가 돌파 시 하락 시나리오 무효 (손절 기준)"
            SignalBias.NEUTRAL_UNCERTAIN ->
                "하단 지지 이탈 또는 상단 저항 돌파 확인 전까지 추격 진입 보류"
        }

        val uncertaintyNotice = if (bias == SignalBias.NEUTRAL_UNCERTAIN) {
            "현재 매수($bullPct%)·매도($bearPct%) 근거가 팽팽하거나 추세 강도(ADX ${String.format("%.1f", adx14)})가 약한 횡보 구간입니다. 억지 시그널보다 확실한 돌파를 기다리세요."
        } else null

        val summary = when (bias) {
            SignalBias.STRONG_BUY -> "추세·오더플로우·패턴이 상승으로 강하게 일치합니다."
            SignalBias.BUY -> "매수 근거가 우세하나 무효화 가격 준수가 필요합니다."
            SignalBias.NEUTRAL_UNCERTAIN -> "방향성 불확실 — 관망 및 지지/저항 돌파 대기 권장."
            SignalBias.SELL -> "매도 압력이 우세하며 상단 저항 경계가 필요합니다."
            SignalBias.STRONG_SELL -> "하락 추세와 매도 체결이 동반되어 리스크 관리가 최우선입니다."
        }

        return DangunSignal(
            bias = bias,
            confidencePercent = if (bias == SignalBias.NEUTRAL_UNCERTAIN) diff else maxOf(bullPct, bearPct),
            bullishScore = bullPct,
            bearishScore = bearPct,
            invalidationPrice = invalidationPrice,
            invalidationReason = invalidationReason,
            uncertaintyNotice = uncertaintyNotice,
            summary = summary,
            factors = factors.sortedByDescending { it.weight },
            topPattern = topPattern,
            detectedPatterns = patterns,
            cvdDivergence = cvdDiv
        )
    }
}
