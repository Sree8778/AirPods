package dev.podbridge.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import dev.podbridge.protocol.ProximityInfo
import dev.podbridge.protocol.ProximityParser

/** Listens for AirPods' BLE "proximity pairing" adverts (battery, lid, in-ear, signal strength). */
class ProximityScanner(context: Context, private val onResult: (ProximityInfo) -> Unit) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var running = false

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = handle(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::handle)
        override fun onScanFailed(errorCode: Int) { Log.w(TAG, "BLE scan failed: $errorCode") }
    }

    private fun handle(result: ScanResult) {
        val data = result.scanRecord?.getManufacturerSpecificData(ProximityParser.APPLE_COMPANY_ID) ?: return
        ProximityParser.parse(data, result.rssi)?.let(onResult)
    }

    @SuppressLint("MissingPermission")
    fun start(lowLatency: Boolean) {
        val scanner = adapter?.bluetoothLeScanner ?: return
        if (running) return
        val filter = ScanFilter.Builder()
            .setManufacturerData(
                ProximityParser.APPLE_COMPANY_ID,
                byteArrayOf(ProximityParser.TYPE_PROXIMITY_PAIRING.toByte()),
                byteArrayOf(0xFF.toByte()),
            ).build()
        val settings = ScanSettings.Builder()
            .setScanMode(if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER)
            .build()
        try {
            scanner.startScan(listOf(filter), settings, callback)
            running = true
        } catch (e: SecurityException) {
            Log.w(TAG, "No scan permission", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        if (!running) return
        try { adapter?.bluetoothLeScanner?.stopScan(callback) } catch (_: Exception) {}
        running = false
    }

    companion object { private const val TAG = "ProximityScanner" }
}
