package com.inducement.signals.logic

import com.inducement.signals.model.*

/**
 * Combines HTF bias, liquidity sweep, FVG, structure shift, session timing and
 * premium/discount into a single confluence check, producing a Signal only when
 * the configured ConfluenceMode's required conditions are met.
 *
 * IMPORTANT — what this engine is and isn't:
 * - It is a rule-based encoding of the discretionary concepts in the source material
 *   (liquidity sweep = "Algo Candle" trap, FVG = "imbalance/void", structure shift =
 *   "momentum shift", session/90-min timing = "Power of Time").
 * - It is NOT a guarantee of accuracy. The source material itself states an ~80% HTF
 *   continuation rate and ~75% "edge" at best — never 100%. Treat confluenceScore as
 *   "how many of our own rules agreed", not a probability of winning.
 *
 * candlesHTF: higher timeframe candles (e.g. 4h or 1d) — used for bias + premium/discount range
 * candlesLTF: lower timeframe candles (e.g. 5m or 15m) — used for sweep/FVG/structure shift/entry
 */
class ConfluenceEngine(
    private val swingLookback: Int = 2,
    private val fvgWindow: Int = 10,
    private val sweepRejectionWindow: Int = 3
) {

    fun evaluate(
        symbol: String,
        candlesHTF: List<Candle>,
        candlesLTF: List<Candle>,
        mode: ConfluenceMode
    ): Signal? {
        if (candlesHTF.size < 10 || candlesLTF.size < 20) return null

        val lastLTF = candlesLTF.last()
        val reasons = mutableListOf<ConfluenceReason>()
        var score = 0
        var maxScore = 0

        // 1. HTF Bias --------------------------------------------------------
        maxScore += 1
        val bias = SwingStructure.readBias(candlesHTF, swingLookback)
        if (bias == SwingStructure.Bias.RANGING) return null // no directional edge, skip
        score += 1
        reasons.add(
            ConfluenceReason(
                "HTF Bias",
                if (bias == SwingStructure.Bias.BULLISH) "Higher-high / higher-low structure (bullish)"
                else "Lower-high / lower-low structure (bearish)"
            )
        )
        val direction = if (bias == SwingStructure.Bias.BULLISH) Direction.BUY else Direction.SELL

        // 2. Liquidity Sweep against HTF direction (the "trap") --------------
        maxScore += 1
        val sweep = LiquiditySweepDetector.findRecentSweep(candlesLTF, swingLookback, sweepRejectionWindow)
            ?: return null // no trap, no trade — this is the core trigger, mandatory in both modes
        val sweepMatchesDirection =
            (direction == Direction.BUY && !sweep.isHighSweep) ||   // bullish: swept a LOW then reversed up
            (direction == Direction.SELL && sweep.isHighSweep)      // bearish: swept a HIGH then reversed down
        if (!sweepMatchesDirection) return null
        score += 1
        reasons.add(
            ConfluenceReason(
                "Liquidity Sweep",
                "Price swept ${if (sweep.isHighSweep) "a swing high" else "a swing low"} " +
                    "at ${"%.5f".format(sweep.sweptLevel)} and closed back inside (trap/inducement)"
            )
        )

        // 3. Fair Value Gap / imbalance formed by the sweep candle -----------
        maxScore += 1
        val fvg = FvgDetector.findRecentFvg(candlesLTF, fvgWindow)
        val fvgMatches = fvg != null && fvg.isBullish == (direction == Direction.BUY)
        if (fvgMatches) {
            score += 1
            reasons.add(
                ConfluenceReason(
                    "Fair Value Gap",
                    "${if (direction == Direction.BUY) "Bullish" else "Bearish"} imbalance between " +
                        "${"%.5f".format(fvg!!.gapBottom)} and ${"%.5f".format(fvg.gapTop)}"
                )
            )
        } else if (mode == ConfluenceMode.STRICT) {
            return null // strict mode requires FVG confirmation
        }

        // 4. Market Structure Shift confirmation ------------------------------
        maxScore += 1
        val mss = SwingStructure.detectStructureShift(candlesLTF, swingLookback)
        val mssMatches = (mss == SwingStructure.Direction.BULLISH && direction == Direction.BUY) ||
            (mss == SwingStructure.Direction.BEARISH && direction == Direction.SELL)
        if (mssMatches) {
            score += 1
            reasons.add(ConfluenceReason("Structure Shift", "LTF closed beyond prior swing point, confirming reversal"))
        } else if (mode == ConfluenceMode.STRICT) {
            return null // strict mode requires confirmed structure shift, not just a wick
        }

        // 5. Premium / Discount filter (HTF range) ----------------------------
        maxScore += 1
        val htfHigh = candlesHTF.takeLast(50).maxOf { it.high }
        val htfLow = candlesHTF.takeLast(50).minOf { it.low }
        val zone = PremiumDiscount.zoneFor(lastLTF.close, htfHigh, htfLow)
        val zoneMatches = (direction == Direction.BUY && zone == PremiumDiscount.Zone.DISCOUNT) ||
            (direction == Direction.SELL && zone == PremiumDiscount.Zone.PREMIUM)
        if (zoneMatches) {
            score += 1
            reasons.add(
                ConfluenceReason(
                    "Premium/Discount",
                    "Price is trading in ${if (direction == Direction.BUY) "discount" else "premium"} " +
                        "relative to the recent HTF range"
                )
            )
        } else if (mode == ConfluenceMode.STRICT) {
            return null // strict mode wants the trade priced correctly, not chasing mid-range
        }

        // 6. Session context (informational, not a hard filter) ---------------
        val session = SessionClock.sessionFor(lastLTF.openTime)
        reasons.add(ConfluenceReason("Session", "Signal formed during ${session.name.replace('_', ' ')} session"))
        if (SessionClock.isInManipulationWindow(lastLTF.openTime)) {
            reasons.add(
                ConfluenceReason(
                    "Timing Caution",
                    "Inside first 15 min of a 90-min cycle — source material flags this as a manipulation-prone window"
                )
            )
        }

        // --- Build stop loss / take profit from the swept swing point ---
        val stopBuffer = lastLTF.range * 0.25
        val stopLoss = if (direction == Direction.BUY)
            sweep.sweptLevel - stopBuffer
        else
            sweep.sweptLevel + stopBuffer

        val risk = kotlin.math.abs(lastLTF.close - stopLoss)
        val takeProfit = if (direction == Direction.BUY)
            lastLTF.close + (risk * 2.0)
        else
            lastLTF.close - (risk * 2.0)

        return Signal(
            symbol = symbol,
            direction = direction,
            timestampMillis = lastLTF.closeTime,
            triggerPrice = lastLTF.close,
            suggestedStopLoss = stopLoss,
            suggestedTakeProfit = takeProfit,
            mode = mode,
            session = session,
            reasons = reasons,
            confluenceScore = score,
            maxScore = maxScore
        )
    }
}
