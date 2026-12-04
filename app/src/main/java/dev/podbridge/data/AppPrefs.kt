package dev.podbridge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Prefs(
    val autoPause: Boolean = true,
    val headGestures: Boolean = false,
    val batteryPopup: Boolean = true,
)

/** App-side preferences (things the phone does, not the AirPods). */
class AppPrefs private constructor(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val _prefs = MutableStateFlow(read())
    val prefs: StateFlow<Prefs> = _prefs
    val value: Prefs get() = _prefs.value

    private fun read() = Prefs(
        autoPause = sp.getBoolean("autoPause", true),
        headGestures = sp.getBoolean("headGestures", false),
        batteryPopup = sp.getBoolean("batteryPopup", true),
    )

    fun update(block: (Prefs) -> Prefs) {
        val p = block(_prefs.value)
        sp.edit()
            .putBoolean("autoPause", p.autoPause)
            .putBoolean("headGestures", p.headGestures)
            .putBoolean("batteryPopup", p.batteryPopup)
            .apply()
        _prefs.value = p
    }

    companion object {
        @Volatile private var instance: AppPrefs? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AppPrefs(context.applicationContext).also { instance = it }
        }
    }
}
