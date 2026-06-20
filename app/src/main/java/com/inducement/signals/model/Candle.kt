package com.inducement.signals.model

/**
 * A single OHLC candle from Binance klines.
 */
data class Candle(
    val openTime: Long,   // epoch millis, candle open
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val closeTime: Long
) {
    val isBullish: Boolean get() = close > open
    val isBearish: Boolean get() = close < open
    val bodyHigh: Double get() = maxOf(open, close)
    val bodyLow: Double get() = minOf(open, close)
    val range: Double get() = high - low
}
