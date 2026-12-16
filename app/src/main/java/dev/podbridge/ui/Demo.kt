package dev.podbridge.ui

import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * Demo mode, for screenshots and screen recordings: shows AirPods and devices by their product name
 * ("AirPods Pro 3", "iPad") instead of their owner's name, and hides serial numbers. Only changes what's shown;
 * nothing saved is touched. Works in debug builds only, turned on with:
 *   adb shell setprop debug.ezpair.demo 1   (then restart the app; set it to 0 to turn it off)
 */
object Demo {
    @Volatile var enabled = false
        private set

    fun init(context: Context) {
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        enabled = debuggable && try {
            Runtime.getRuntime().exec(arrayOf("getprop", "debug.ezpair.demo")).inputStream.bufferedReader().readText().trim() == "1"
        } catch (_: Exception) { false }
    }

    private val owner = Regex("^.+?['’]s\\s+")

    /** "Alex's AirPods Pro" becomes "AirPods Pro" in demo mode. */
    fun name(raw: String?): String? = if (enabled && raw != null) raw.replace(owner, "") else raw

    fun serial(raw: String?): String? = if (enabled && raw != null) "Hidden" else raw

    private val demoPlaces = listOf(
        Triple(40.7812, -73.9665, "Central Park, New York"),
        Triple(40.7580, -73.9855, "Times Square, New York"),
        Triple(40.7484, -73.9857, "Fifth Avenue, New York"),
        Triple(40.7061, -73.9969, "Brooklyn Bridge, New York"),
    )

    /** In demo mode, moves every Find My location to a public place, so the map never shows where you've been. */
    fun lastSeen(entries: List<dev.podbridge.data.LastSeen>): List<dev.podbridge.data.LastSeen> =
        if (!enabled) entries else entries.mapIndexed { i, e ->
            if (!e.hasLocation) e else demoPlaces[i % demoPlaces.size].let { (lat, lon, addr) ->
                e.copy(latitude = lat, longitude = lon, address = addr, deviceName = name(e.deviceName) ?: e.deviceName)
            }
        }

    /** In demo mode, trusted places show as "Home", "Work" and so on instead of their real address. */
    fun placeName(index: Int, raw: String): String =
        if (enabled) listOf("Home", "Work", "Gym", "Family").getOrElse(index) { "Place ${index + 1}" } else raw
}
