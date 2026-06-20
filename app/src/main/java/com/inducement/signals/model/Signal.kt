package com.inducement.signals.model

enum class Direction { BUY, SELL }

enum class ConfluenceMode {
    /** HTF bias + liquidity sweep + FVG + market structure shift + premium/discount filter. Fewer, higher-quality signals. */
    STRICT,
    /** HTF bias + liquidity sweep + FVG (structure shift optional). More signals, lower bar. */
    MEDIUM
}

enum class TradingSession { ASIA, LONDON, NEW_YORK, OFF_SESSION }

/**
 * A single reason that contributed to a signal firing.
 * Kept human-readable so the UI can show *why* a signal triggered ("explain, don't trust").
 */
data class ConfluenceReason(val label: String, val detail: String)

data class Signal(
    val symbol: String,
    val direction: Direction,
    val timestampMillis: Long,
    val triggerPrice: Double,
    val suggestedStopLoss: Double,
    val suggestedTakeProfit: Double,
    val mode: ConfluenceMode,
    val session: TradingSession,
    val reasons: List<ConfluenceReason>,
    val confluenceScore: Int,   // out of maxScore, for display only
    val maxScore: Int
) {
    val riskRewardRatio: Double
        get() {
            val risk = kotlin.math.abs(triggerPrice - suggestedStopLoss)
            val reward = kotlin.math.abs(suggestedTakeProfit - triggerPrice)
            return if (risk == 0.0) 0.0 else reward / risk
        }
}
