package com.inducement.signals.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.inducement.signals.data.SignalScanService
import com.inducement.signals.databinding.ActivityMainBinding
import com.inducement.signals.model.ConfluenceMode

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: SignalAdapter
    private var selectedMode: ConfluenceMode = ConfluenceMode.MEDIUM

    private val notifPermissionRequestCode = 1001
    private val uiRefreshHandler = Handler(Looper.getMainLooper())
    private val uiRefreshIntervalMs = 5_000L

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshSignalList()
            updateStatusText()
            uiRefreshHandler.postDelayed(this, uiRefreshIntervalMs)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = SignalAdapter()
        binding.signalRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.signalRecyclerView.adapter = adapter

        binding.btnModeMedium.isChecked = true
        binding.modeToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedMode = when (checkedId) {
                binding.btnModeStrict.id -> ConfluenceMode.STRICT
                else -> ConfluenceMode.MEDIUM
            }
        }

        binding.btnToggleScan.setOnClickListener {
            if (SignalScanService.isRunning) stopScanning() else startScanningFlow()
        }

        requestNotificationPermissionIfNeeded()
        refreshSignalList()
        updateStatusText()
    }

    override fun onResume() {
        super.onResume()
        uiRefreshHandler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        uiRefreshHandler.removeCallbacks(refreshRunnable)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), notifPermissionRequestCode
                )
            }
        }
    }

    private fun startScanningFlow() {
        val symbol = binding.inputSymbol.text?.toString()?.trim()?.uppercase().orEmpty().ifEmpty { "BTCUSDT" }
        val htf = binding.inputHtf.text?.toString()?.trim().orEmpty().ifEmpty { "4h" }
        val ltf = binding.inputLtf.text?.toString()?.trim().orEmpty().ifEmpty { "15m" }

        val intent = Intent(this, SignalScanService::class.java).apply {
            putExtra(SignalScanService.EXTRA_SYMBOL, symbol)
            putExtra(SignalScanService.EXTRA_HTF_INTERVAL, htf)
            putExtra(SignalScanService.EXTRA_LTF_INTERVAL, ltf)
            putExtra(SignalScanService.EXTRA_MODE, selectedMode.name)
        }
        ContextCompat.startForegroundService(this, intent)
        binding.btnToggleScan.text = "Stop Scanning"
        updateStatusText()
    }

    private fun stopScanning() {
        stopService(Intent(this, SignalScanService::class.java))
        binding.btnToggleScan.text = "Start Scanning"
        updateStatusText()
    }

    private fun updateStatusText() {
        binding.statusText.text = if (SignalScanService.isRunning)
            "Status: running (${selectedMode.name} mode)"
        else
            "Status: stopped"
        binding.btnToggleScan.text = if (SignalScanService.isRunning) "Stop Scanning" else "Start Scanning"
    }

    private fun refreshSignalList() {
        val signals = SignalScanService.lastSignals
        adapter.submitList(signals)
        binding.emptyStateText.visibility =
            if (signals.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        binding.signalRecyclerView.visibility =
            if (signals.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }
}
