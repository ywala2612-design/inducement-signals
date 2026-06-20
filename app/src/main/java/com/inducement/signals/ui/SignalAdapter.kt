package com.inducement.signals.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.inducement.signals.R
import com.inducement.signals.model.Direction
import com.inducement.signals.model.Signal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SignalAdapter(private val items: MutableList<Signal> = mutableListOf()) :
    RecyclerView.Adapter<SignalAdapter.SignalViewHolder>() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun submitList(newItems: List<Signal>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    inner class SignalViewHolder(view: android.view.View) : RecyclerView.ViewHolder(view) {
        val title: android.widget.TextView = view.findViewById(R.id.cardTitle)
        val score: android.widget.TextView = view.findViewById(R.id.cardScore)
        val time: android.widget.TextView = view.findViewById(R.id.cardTime)
        val levels: android.widget.TextView = view.findViewById(R.id.cardLevels)
        val reasons: android.widget.TextView = view.findViewById(R.id.cardReasons)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SignalViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_signal, parent, false)
        return SignalViewHolder(view)
    }

    override fun onBindViewHolder(holder: SignalViewHolder, position: Int) {
        val signal = items[position]
        val directionLabel = if (signal.direction == Direction.BUY) "BUY" else "SELL"
        val color = if (signal.direction == Direction.BUY)
            holder.itemView.context.getColor(R.color.accent_buy)
        else
            holder.itemView.context.getColor(R.color.accent_sell)

        holder.title.text = "${signal.symbol} — $directionLabel"
        holder.title.setTextColor(color)
        holder.score.text = "${signal.confluenceScore}/${signal.maxScore} (${signal.mode.name})"
        holder.time.text = dateFormat.format(Date(signal.timestampMillis))
        holder.levels.text = "Entry ${fmt(signal.triggerPrice)} | SL ${fmt(signal.suggestedStopLoss)} | " +
            "TP ${fmt(signal.suggestedTakeProfit)} | R:R ${"%.1f".format(signal.riskRewardRatio)}"
        holder.reasons.text = signal.reasons.joinToString("\n") { "• ${it.label}: ${it.detail}" }
    }

    private fun fmt(value: Double): String = "%.5f".format(value)

    override fun getItemCount(): Int = items.size
}
