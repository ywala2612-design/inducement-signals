package com.inducement.signals.logic

import com.inducement.signals.model.Candle

data class LiquiditySweep(
    val sweptLevel: Double,
    val sweptSwing: SwingPoint,
    val sweepCandleIndex: Int,
    val isHighSweep: Boolean   // true = swept a high (bearish trap), false = swept a low (bullish trap)
)

/**
 * Detects a "liquidity grab / trap": price wicks beyond a prior swing high or low
 * (taking out resting stops — the "INDUCEMENT IS JUST A LIQUIDITY" concept from
 * Algorithm Theory) and then CLOSES back on the other side of that level within a
 * small number of candles. This rejects the pure wick poke (which is just noise)
 * and only counts sweeps that show rejection — the "trap" the source material
 * repeatedly describes as build-up -> grab -> reverse.
 */
object LiquiditySweepDetector {

    fun findRecentSweep(
        candles: List<Candle>,
        swingLookback: Int = 2,
        rejectionWithinCandles: Int = 3
    ): LiquiditySweep? {
        if (candles.size < swingLookback * 2 + 5) return null

        val highs = SwingStructure.findSwingHighs(candles.dropLast(rejectionWithinCandles + 1), swingLookback)
        val lows = SwingStructure.findSwingLows(candles.dropLast(rejectionWithinCandles + 1), swingLookback)

        val recentHigh = highs.maxByOrNull { it.index }
        val recentLow = lows.maxByOrNull { it.index }

        val searchStart = maxOf((recentHigh?.index ?: 0), (recentLow?.index ?: 0)) + 1
        val searchEnd = candles.size - 1
        if (searchStart > searchEnd) return null

        // Check for a high sweep (bearish trap): wick above recentHigh, then close back below it
        if (recentHigh != null) {
            for (i in searchStart..searchEnd) {
                val c = candles[i]
                if (c.high > recentHigh.price) {
                    // look for rejection: a close back below the level within window
                    val windowEnd = minOf(i + rejectionWithinCandles, candles.size - 1)
                    for (j in i..windowEnd) {
                        if (candles[j].close < recentHigh.price) {
                            return LiquiditySweep(
                                sweptLevel = recentHigh.price,
                                sweptSwing = recentHigh,
                                sweepCandleIndex = i,
                                isHighSweep = true
                            )
                        }
                    }
                }
            }
        }

        // Check for a low sweep (bullish trap): wick below recentLow, then close back above it
        if (recentLow != null) {
            for (i in searchStart..searchEnd) {
                val c = candles[i]
                if (c.low < recentLow.price) {
                    val windowEnd = minOf(i + rejectionWithinCandles, candles.size - 1)
                    for (j in i..windowEnd) {
                        if (candles[j].close > recentLow.price) {
                            return LiquiditySweep(
                                sweptLevel = recentLow.price,
                                sweptSwing = recentLow,
                                sweepCandleIndex = i,
                                isHighSweep = false
                            )
                        }
                    }
                }
            }
        }

        return null
    }
}
