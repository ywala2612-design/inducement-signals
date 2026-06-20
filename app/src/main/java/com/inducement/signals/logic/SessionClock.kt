package com.inducement.signals.logic

import com.inducement.signals.model.TradingSession
import java.util.Calendar
import java.util.TimeZone

/**
 * Session windows in UTC, matching the "Power of Time" section of Inducement Cycles:
 * Asia / London / New York. Boundaries are approximate (sessions overlap in reality)
 * but good enough for a confluence filter, not for precision timing claims.
 */
object SessionClock {

    private val utc = TimeZone.getTimeZone("UTC")

    fun sessionFor(epochMillis: Long): TradingSession {
        val cal = Calendar.getInstance(utc)
        cal.timeInMillis = epochMillis
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0 until 8 -> TradingSession.ASIA
            in 8 until 13 -> TradingSession.LONDON
            in 13 until 21 -> TradingSession.NEW_YORK
            else -> TradingSession.OFF_SESSION
        }
    }

    /**
     * Minutes elapsed since the most recent 90-minute boundary, counted from
     * 00:00 UTC (the document's "midnight NY-adjacent" reference). Used to flag
     * the first ~15 minutes of each 90-min cycle as the "manipulation period"
     * the source material warns to watch closely rather than chase.
     */
    fun minutesIntoCurrentCycle(epochMillis: Long, cycleMinutes: Int = 90): Int {
        val cal = Calendar.getInstance(utc)
        cal.timeInMillis = epochMillis
        val minutesSinceMidnight = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return minutesSinceMidnight % cycleMinutes
    }

    fun isInManipulationWindow(epochMillis: Long, windowMinutes: Int = 15): Boolean =
        minutesIntoCurrentCycle(epochMillis) < windowMinutes
}

/**
 * Premium/Discount filter based on a recent HTF range, using the daily-open-relative
 * 50% split described in both documents (above midpoint = premium/expensive,
 * below = discount/cheap).
 */
object PremiumDiscount {

    enum class Zone { PREMIUM, DISCOUNT, EQUILIBRIUM }

    fun zoneFor(price: Double, rangeHigh: Double, rangeLow: Double): Zone {
        if (rangeHigh <= rangeLow) return Zone.EQUILIBRIUM
        val midpoint = (rangeHigh + rangeLow) / 2.0
        val band = (rangeHigh - rangeLow) * 0.05 // small buffer around midpoint
        return when {
            price > midpoint + band -> Zone.PREMIUM
            price < midpoint - band -> Zone.DISCOUNT
            else -> Zone.EQUILIBRIUM
        }
    }
}
