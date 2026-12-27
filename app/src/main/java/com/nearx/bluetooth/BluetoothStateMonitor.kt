package com.nearx.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class BluetoothHardwareStatus(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val supportsBleAdvertising: Boolean = false,
    val supportsBleScanning: Boolean = false,
    val adapterName: String = ""
)

@Singleton
class BluetoothStateMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _status = MutableStateFlow(readCurrentStatus())
    val status: StateFlow<BluetoothHardwareStatus> = _status.asStateFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                _status.value = readCurrentStatus()
            }
        }
    }

    fun startMonitoring() {
        if (registered) return
        context.registerReceiver(receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        registered = true
        _status.value = readCurrentStatus()
    }

    fun stopMonitoring() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    fun refresh() {
        _status.value = readCurrentStatus()
    }

    private fun readCurrentStatus(): BluetoothHardwareStatus {
        val bt = adapter ?: return BluetoothHardwareStatus(isSupported = false)
        val safeName = runCatching { bt.name.orEmpty() }.getOrDefault("")
        return BluetoothHardwareStatus(
            isSupported = true,
            isEnabled = bt.isEnabled,
            supportsBleAdvertising = bt.bluetoothLeAdvertiser != null,
            supportsBleScanning = bt.bluetoothLeScanner != null,
            adapterName = safeName
        )
    }
}
