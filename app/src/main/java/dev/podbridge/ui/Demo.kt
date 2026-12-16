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
}
