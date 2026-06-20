package com.inducement.signals.logic

import com.inducement.signals.model.Candle

data class FairValueGap(
    val startIndex: Int,   // index of candle 1 (of the 3-candle pattern)
    val gapTop: Double,
    val gapBottom: Double,
    val isBullish: Boolean
)

/**
 * Detects Fair Value Gaps / "liquidity voids" — the 3-candle imbalance pattern that
 * both source documents call the footprint of an "Algo Candle": a displacement candle
 * that leaves a gap between candle 1 and candle 3, which the algorithm later "needs to
 * fill" before price can continue or reverse.
 *
 * Bullish FVG: candle1.high < candle3.low (gap between them, untouched by candle2)
 * Bearish FVG: candle1.low > candle3.high
 */
object FvgDetector {

    fun findRecentFvg(candles: List<Candle>, withinLastN: Int = 10): FairValueGap? {
        if (candles.size < 3) return null
        val start = maxOf(0, candles.size - withinLastN)

        var found: FairValueGap? = null
        for (i in start until candles.size - 2) {
            val c1 = candles[i]
            val c3 = candles[i + 2]

            if (c1.high < c3.low) {
                found = FairValueGap(i, gapTop = c3.low, gapBottom = c1.high, isBullish = true)
            } else if (c1.low > c3.high) {
                found = FairValueGap(i, gapTop = c1.low, gapBottom = c3.high, isBullish = false)
            }
        }
        return found // keep the most recent one found in the window
    }

    /** True if the most recent close has re-entered (tapped into) the FVG box. */
    fun isPriceInsideGap(gap: FairValueGap, price: Double): Boolean =
        price in gap.gapBottom..gap.gapTop
}
