package com.nearx.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.nearx.core.permissions.BluetoothPermissionHelper
import com.nearx.core.protocol.ProtocolConstants
import com.nearx.domain.model.DiscoveredDevice
import com.nearx.domain.model.DiscoverySource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles BLE low-power discovery (advertising & scanning) ONLY.
 *
 * Important protocol distinction:
 * - BLE advertisements carry only a compact service UUID + short NearX peerId hint (<= 31 bytes)
 *   to keep power draw low and avoid Android Classic discovery radio interference.
 * - Actual chat messages, handshakes, and large file transfers NEVER travel over BLE GATT;
 *   they hand off to Bluetooth Classic RFCOMM sockets managed by [RfcommConnectionManager].
 */
@Singleton
class BleDiscoveryManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateMonitor: BluetoothStateMonitor
) {
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isAdvertising = MutableStateFlow(false)
    val isAdvertising: StateFlow<Boolean> = _isAdvertising.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<Map<String, DiscoveredDevice>>(emptyMap())
    val discoveredDevices: StateFlow<Map<String, DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!BluetoothPermissionHelper.hasConnectPermission(context)) return
            val device = result.device ?: return
            val address = device.address ?: return
            val record = result.scanRecord
            val serviceBytes = record?.getServiceData(ParcelUuid(ProtocolConstants.BLE_DISCOVERY_SERVICE_UUID))
            val peerIdHint = serviceBytes?.toString(Charsets.UTF_8)?.take(24).orEmpty()
            val displayName = record?.deviceName ?: device.name ?: peerIdHint.ifBlank { "NearX Device" }

            val entry = DiscoveredDevice(
                address = address,
                name = displayName,
                peerIdHint = peerIdHint,
                rssi = result.rssi,
                source = DiscoverySource.BLE_ADVERTISEMENT,
                isPaired = device.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED,
                lastSeenAt = System.currentTimeMillis()
            )
            _discoveredDevices.value = _discoveredDevices.value.toMutableMap().apply {
                put(address, entry)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _lastError.value = "BLE scan failed (code $errorCode). Ensure Bluetooth is enabled."
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            _isAdvertising.value = true
            _lastError.value = null
        }

        override fun onStartFailure(errorCode: Int) {
            _isAdvertising.value = false
            _lastError.value = "BLE advertising failed (code $errorCode). Device may lack peripheral mode."
        }
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        val adapter = stateMonitor.adapter
        if (adapter == null || !adapter.isEnabled) {
            _lastError.value = "Bluetooth is turned off. Enable Bluetooth in system settings."
            return
        }
        if (!BluetoothPermissionHelper.hasScanPermission(context)) {
            _lastError.value = "Bluetooth scan permission is required to discover nearby devices."
            return
        }
        if (_isScanning.value) return

        val scanner: BluetoothLeScanner? = adapter.bluetoothLeScanner
        if (scanner == null) {
            _lastError.value = "BLE scanner unavailable on this device."
            return
        }

        // Seed bonded Classic devices so users can reconnect even if peer BLE advertising is off
        if (BluetoothPermissionHelper.hasConnectPermission(context)) {
            val bonded = adapter.bondedDevices.orEmpty().map { dev ->
                dev.address to DiscoveredDevice(
                    address = dev.address,
                    name = dev.name ?: dev.address,
                    peerIdHint = "",
                    rssi = null,
                    source = DiscoverySource.CLASSIC_BONDED,
                    isPaired = true,
                    lastSeenAt = System.currentTimeMillis()
                )
            }.toMap()
            _discoveredDevices.value = bonded + _discoveredDevices.value
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(ProtocolConstants.BLE_DISCOVERY_SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(listOf(filter), settings, scanCallback)
            _isScanning.value = true
            _lastError.value = null
        }.onFailure { err ->
            _isScanning.value = false
            _lastError.value = err.message ?: "Unable to start BLE scan."
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (!_isScanning.value) return
        runCatching {
            if (BluetoothPermissionHelper.hasScanPermission(context)) {
                stateMonitor.adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising(shortPeerId: String) {
        val adapter = stateMonitor.adapter
        if (adapter == null || !adapter.isEnabled) return
        if (!BluetoothPermissionHelper.hasAdvertisePermission(context)) {
            _lastError.value = "Bluetooth advertise permission is needed for nearby discovery."
            return
        }
        if (_isAdvertising.value) return
        val advertiser: BluetoothLeAdvertiser = adapter.bluetoothLeAdvertiser ?: run {
            _lastError.value = "This handset does not support BLE peripheral advertising. Use QR pairing instead."
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(false) // Transport handoff uses Classic RFCOMM, not BLE GATT
            .build()

        val hintBytes = shortPeerId.take(12).toByteArray(Charsets.UTF_8)
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false) // Avoid exceeding legacy 31-byte BLE adv packet
            .addServiceUuid(ParcelUuid(ProtocolConstants.BLE_DISCOVERY_SERVICE_UUID))
            .addServiceData(ParcelUuid(ProtocolConstants.BLE_DISCOVERY_SERVICE_UUID), hintBytes)
            .build()

        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        runCatching {
            advertiser.startAdvertising(settings, data, scanResponse, advertiseCallback)
        }.onFailure { err ->
            _lastError.value = err.message ?: "Unable to advertise over BLE."
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertising() {
        if (!_isAdvertising.value) return
        runCatching {
            if (BluetoothPermissionHelper.hasAdvertisePermission(context)) {
                stateMonitor.adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
            }
        }
        _isAdvertising.value = false
    }

    fun clearError() {
        _lastError.value = null
    }
}
