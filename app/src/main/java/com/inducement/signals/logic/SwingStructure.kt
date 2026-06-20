package com.inducement.signals.logic

import com.inducement.signals.model.Candle

data class SwingPoint(val index: Int, val price: Double, val time: Long, val isHigh: Boolean)

/**
 * Detects fractal swing highs/lows: a candle whose high (or low) is more extreme
 * than `lookback` candles on each side. This is the chart-reading equivalent of what
 * the source material calls "structure highs and lows" used to define HTF/LTF bias,
 * strong/weak highs and lows, and break-of-structure points.
 */
object SwingStructure {

    fun findSwingHighs(candles: List<Candle>, lookback: Int = 2): List<SwingPoint> {
        val swings = mutableListOf<SwingPoint>()
        if (candles.size < lookback * 2 + 1) return swings
        for (i in lookback until candles.size - lookback) {
            val candidate = candles[i].high
            var isSwing = true
            for (j in i - lookback..i + lookback) {
                if (j == i) continue
                if (candles[j].high >= candidate) { isSwing = false; break }
            }
            if (isSwing) swings.add(SwingPoint(i, candidate, candles[i].openTime, isHigh = true))
        }
        return swings
    }

    fun findSwingLows(candles: List<Candle>, lookback: Int = 2): List<SwingPoint> {
        val swings = mutableListOf<SwingPoint>()
        if (candles.size < lookback * 2 + 1) return swings
        for (i in lookback until candles.size - lookback) {
            val candidate = candles[i].low
            var isSwing = true
            for (j in i - lookback..i + lookback) {
                if (j == i) continue
                if (candles[j].low <= candidate) { isSwing = false; break }
            }
            if (isSwing) swings.add(SwingPoint(i, candidate, candles[i].openTime, isHigh = false))
        }
        return swings
    }

    enum class Bias { BULLISH, BEARISH, RANGING }

    /**
     * Reads HTF bias from the sequence of recent swing highs/lows:
     * higher-high + higher-low => BULLISH, lower-high + lower-low => BEARISH, else RANGING.
     * Mirrors "Algo Market Structure" from Algorithm Theory: structure is the map that
     * tells you whether you're in continuation or correction.
     */
    fun readBias(candles: List<Candle>, lookback: Int = 2): Bias {
        val highs = findSwingHighs(candles, lookback)
        val lows = findSwingLows(candles, lookback)
        if (highs.size < 2 || lows.size < 2) return Bias.RANGING

        val lastTwoHighs = highs.takeLast(2)
        val lastTwoLows = lows.takeLast(2)

        val higherHigh = lastTwoHighs[1].price > lastTwoHighs[0].price
        val higherLow = lastTwoLows[1].price > lastTwoLows[0].price
        val lowerHigh = lastTwoHighs[1].price < lastTwoHighs[0].price
        val lowerLow = lastTwoLows[1].price < lastTwoLows[0].price

        return when {
            higherHigh && higherLow -> Bias.BULLISH
            lowerHigh && lowerLow -> Bias.BEARISH
            else -> Bias.RANGING
        }
    }

    /**
     * Market Structure Shift (MSS): the most recent candle CLOSES beyond the most recent
     * opposite-side swing point (not just a wick poke). This is the "shift in structure"
     * / "momentum shift" referenced throughout both source documents as a confirmation,
     * distinct from a fake wick-only break.
     */
    fun detectStructureShift(candles: List<Candle>, lookback: Int = 2): Direction? {
        if (candles.isEmpty()) return null
        val highs = findSwingHighs(candles.dropLast(1), lookback)
        val lows = findSwingLows(candles.dropLast(1), lookback)
        val last = candles.last()

        val lastHigh = highs.maxByOrNull { it.index }
        val lastLow = lows.maxByOrNull { it.index }

        if (lastHigh != null && last.close > lastHigh.price) return Direction.BULLISH
        if (lastLow != null && last.close < lastLow.price) return Direction.BEARISH
        return null
    }

    enum class Direction { BULLISH, BEARISH }
}
