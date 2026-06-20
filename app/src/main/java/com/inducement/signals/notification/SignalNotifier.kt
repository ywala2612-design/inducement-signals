package com.inducement.signals.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.inducement.signals.R
import com.inducement.signals.model.Direction
import com.inducement.signals.model.Signal

object SignalNotifier {

    private const val CHANNEL_ID = "signals_channel"
    private var notificationIdCounter = 1000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_signals),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_signals_desc)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun notify(context: Context, signal: Signal) {
        ensureChannel(context)

        val directionLabel = if (signal.direction == Direction.BUY) "BUY" else "SELL"
        val title = "${signal.symbol}: $directionLabel signal (${signal.confluenceScore}/${signal.maxScore})"
        val body = buildString {
            append("Entry ~${"%.5f".format(signal.triggerPrice)} | ")
            append("SL ${"%.5f".format(signal.suggestedStopLoss)} | ")
            append("TP ${"%.5f".format(signal.suggestedTakeProfit)} | ")
            append("R:R ${"%.1f".format(signal.riskRewardRatio)}")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                body + "\n\n" + signal.reasons.joinToString("\n") { "• ${it.label}: ${it.detail}" }
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationIdCounter++, notification)
    }
}
