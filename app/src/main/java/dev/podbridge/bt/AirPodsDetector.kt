package dev.podbridge.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.ParcelUuid

object AirPodsDetector {
    /** SDP service UUID AirPods advertise for the AAP control channel. */
    private val AAP_UUID = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")

    @SuppressLint("MissingPermission")
    fun isAirPods(device: BluetoothDevice): Boolean = try {
        device.uuids?.any { it == AAP_UUID } == true ||
            device.name?.contains("AirPods", ignoreCase = true) == true
    } catch (_: SecurityException) { false }

    /** Bonded AirPods that are currently connected (used when the app is opened manually). */
    @SuppressLint("MissingPermission")
    fun connectedAirPods(context: Context): BluetoothDevice? = try {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        adapter?.bondedDevices?.firstOrNull { d ->
            isAirPods(d) && isConnected(d)
        }
    } catch (_: SecurityException) { null }

    /** Paired AirPods (connected or not) — used to reconnect after another device took them. */
    @SuppressLint("MissingPermission")
    fun bondedAirPods(context: Context): BluetoothDevice? = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices?.firstOrNull { isAirPods(it) }
    } catch (_: SecurityException) { null }

    /** BluetoothDevice.isConnected() is hidden but stable; reflect it. */
    private fun isConnected(device: BluetoothDevice): Boolean = try {
        device.javaClass.getMethod("isConnected").invoke(device) as Boolean
    } catch (_: Exception) { false }
}
