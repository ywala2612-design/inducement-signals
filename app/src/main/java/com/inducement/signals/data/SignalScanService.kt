package com.inducement.signals.data

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.inducement.signals.R
import com.inducement.signals.logic.ConfluenceEngine
import com.inducement.signals.model.ConfluenceMode
import com.inducement.signals.notification.SignalNotifier
import com.inducement.signals.ui.MainActivity
import kotlinx.coroutines.*

/**
 * Foreground service that polls Binance every [scanIntervalMs] for the configured
 * symbol/timeframe pair, runs the ConfluenceEngine, and posts a notification when
 * a new signal is found. Foreground (not WorkManager) is used because scans need
 * sub-15-minute cadence for lower timeframes, which WorkManager's periodic minimum
 * doesn't reliably support.
 */
class SignalScanService : Service() {

    companion object {
        const val EXTRA_SYMBOL = "symbol"
        const val EXTRA_HTF_INTERVAL = "htf_interval"
        const val EXTRA_LTF_INTERVAL = "ltf_interval"
        const val EXTRA_MODE = "mode"
        const val FOREGROUND_NOTIFICATION_ID = 1
        const val SERVICE_CHANNEL_ID = "signal_service_channel"

        var isRunning: Boolean = false
            private set

        var lastSignals: MutableList<com.inducement.signals.model.Signal> = mutableListOf()
            private set
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null
    private val client = BinanceClient()
    private val engine = ConfluenceEngine()

    private var lastSignalTimestamp: Long = 0L
    private val scanIntervalMs = 60_000L // re-check every 60s; candle close gating prevents dup alerts

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val symbol = intent?.getStringExtra(EXTRA_SYMBOL) ?: "BTCUSDT"
        val htfInterval = intent?.getStringExtra(EXTRA_HTF_INTERVAL) ?: "4h"
        val ltfInterval = intent?.getStringExtra(EXTRA_LTF_INTERVAL) ?: "15m"
        val modeName = intent?.getStringExtra(EXTRA_MODE) ?: ConfluenceMode.MEDIUM.name
        val mode = runCatching { ConfluenceMode.valueOf(modeName) }.getOrDefault(ConfluenceMode.MEDIUM)

        startForeground(FOREGROUND_NOTIFICATION_ID, buildForegroundNotification(symbol))
        isRunning = true

        scanJob?.cancel()
        scanJob = serviceScope.launch {
            while (isActive) {
                runCatching { scanOnce(symbol, htfInterval, ltfInterval, mode) }
                    .onFailure { it.printStackTrace() }
                delay(scanIntervalMs)
            }
        }

        return START_STICKY
    }

    private suspend fun scanOnce(symbol: String, htfInterval: String, ltfInterval: String, mode: ConfluenceMode) {
        val htfCandles = client.getKlines(symbol, htfInterval, limit = 100)
        val ltfCandles = client.getKlines(symbol, ltfInterval, limit = 150)
        if (htfCandles.isEmpty() || ltfCandles.isEmpty()) return

        // Only evaluate on a freshly closed LTF candle to avoid re-firing mid-candle noise.
        val latestCloseTime = ltfCandles.last().closeTime
        if (latestCloseTime <= lastSignalTimestamp) return

        val signal = engine.evaluate(symbol, htfCandles, ltfCandles, mode) ?: return

        lastSignalTimestamp = latestCloseTime
        lastSignals.add(0, signal)
        if (lastSignals.size > 50) lastSignals.removeAt(lastSignals.size - 1)

        SignalNotifier.notify(applicationContext, signal)
    }

    private fun buildForegroundNotification(symbol: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = android.app.NotificationChannel(
                SERVICE_CHANNEL_ID, "Scanner Status", NotificationManager.IMPORTANCE_LOW
            )
            manager?.createNotificationChannel(channel)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("Scanning $symbol for confluence")
            .setContentText("Running in background — tap to open")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        scanJob?.cancel()
        serviceScope.cancel()
    }
}
