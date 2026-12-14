package dev.podbridge.automation

import android.content.Context
import dev.podbridge.eq.EqPresets
import dev.podbridge.protocol.ListeningMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class TriggerType(val label: String) {
    CONNECTED("When AirPods connect"),
    IN_EAR("When I put them in"),
    OUT_OF_EAR("When I take them out"),
    TIME("At a time"),
}

/** Day bitmask: bit 0 = Sunday … bit 6 = Saturday (Calendar.DAY_OF_WEEK − 1). */
object Days {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0111110
    const val WEEKENDS = 0b1000001
    val SHORT = listOf("S", "M", "T", "W", "T", "F", "S")
    val NAMES = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    fun describe(mask: Int): String = when (mask) {
        ALL -> "every day"
        WEEKDAYS -> "weekdays"
        WEEKENDS -> "weekends"
        0 -> "never"
        else -> (0..6).filter { mask and (1 shl it) != 0 }.joinToString(", ") { NAMES[it] }
    }
}

data class Automation(
    val id: String = UUID.randomUUID().toString(),
    val enabled: Boolean = true,
    val trigger: TriggerType = TriggerType.CONNECTED,
    val hour: Int = 22,
    val minute: Int = 0,
    val days: Int = Days.ALL,
    // Actions — null means "don't change".
    val mode: ListeningMode? = null,
    val conversationAwareness: Boolean? = null,
    /** EQ preset id, or "off" to turn the equalizer off. */
    val eq: String? = null,
    /** Media volume in percent. */
    val volume: Int? = null,
    /** Only run for this pair of AirPods (Bluetooth address); null = any pair. */
    val pairAddress: String? = null,
) {
    val hasActions get() = mode != null || conversationAwareness != null || eq != null || volume != null

    /** Same trigger and actions, ignoring id / enabled (used to hide suggestions already added). */
    fun sameRuleAs(o: Automation): Boolean =
        trigger == o.trigger && mode == o.mode && conversationAwareness == o.conversationAwareness &&
            eq == o.eq && volume == o.volume &&
            (trigger != TriggerType.TIME || (hour == o.hour && minute == o.minute))

    fun whenText(): String = when (trigger) {
        TriggerType.TIME -> "At %d:%02d %s, %s".format(
            if (hour % 12 == 0) 12 else hour % 12, minute, if (hour < 12) "AM" else "PM", Days.describe(days),
        )
        else -> trigger.label
    }

    fun doText(): String = buildList {
        mode?.let { add(it.label) }
        conversationAwareness?.let { add("Conversation Awareness ${if (it) "on" else "off"}") }
        eq?.let { add(if (it == "off") "EQ off" else "EQ ${eqName(it)}") }
        volume?.let { add("Volume $it%") }
    }.joinToString(", ").ifEmpty { "Nothing yet" }

    companion object {
        fun eqName(id: String) = when (id) {
            EqPresets.PERSONAL -> "Personal"
            EqPresets.CUSTOM -> "Custom"
            else -> EqPresets.byId(id)?.name ?: id
        }
    }
}

/**
 * Next time (epoch millis) a TIME automation should fire after [now], or null if no day is selected.
 * Pure function so it can be unit-tested.
 */
fun nextFireTime(now: Long, hour: Int, minute: Int, days: Int, cal: Calendar = Calendar.getInstance()): Long? {
    if (days and Days.ALL == 0) return null
    cal.timeInMillis = now
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    for (i in 0..7) {
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
        if (cal.timeInMillis > now && days and (1 shl dow) != 0) return cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return null
}

/** Persisted automations plus the "allow other apps" switch. */
class AutomationStore private constructor(context: Context) {
    private val sp = context.getSharedPreferences("automations", Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<Automation>> = _items
    private val _allowExternal = MutableStateFlow(sp.getBoolean("external", false))
    val allowExternal: StateFlow<Boolean> = _allowExternal

    fun setAllowExternal(on: Boolean) {
        sp.edit().putBoolean("external", on).apply()
        _allowExternal.value = on
    }

    fun upsert(a: Automation) = save(_items.value.filter { it.id != a.id } + a)
    fun delete(id: String) = save(_items.value.filter { it.id != id })
    fun get(id: String) = _items.value.firstOrNull { it.id == id }

    private fun save(list: List<Automation>) {
        _items.value = list
        sp.edit().putString("items", JSONArray().apply { list.forEach { put(toJson(it)) } }.toString()).apply()
    }

    private fun read(): List<Automation> = try {
        val arr = JSONArray(sp.getString("items", "[]"))
        (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    } catch (_: Exception) { emptyList() }

    companion object {
        @Volatile private var instance: AutomationStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AutomationStore(context.applicationContext).also { instance = it }
        }

        fun toJson(a: Automation): JSONObject = JSONObject()
            .put("id", a.id).put("enabled", a.enabled).put("trigger", a.trigger.name)
            .put("hour", a.hour).put("minute", a.minute).put("days", a.days)
            .apply {
                a.mode?.let { put("mode", it.name) }
                a.conversationAwareness?.let { put("ca", it) }
                a.eq?.let { put("eq", it) }
                a.volume?.let { put("volume", it) }
                a.pairAddress?.let { put("pair", it) }
            }

        fun fromJson(o: JSONObject) = Automation(
            id = o.getString("id"),
            enabled = o.optBoolean("enabled", true),
            trigger = runCatching { TriggerType.valueOf(o.getString("trigger")) }.getOrDefault(TriggerType.CONNECTED),
            hour = o.optInt("hour", 22), minute = o.optInt("minute", 0), days = o.optInt("days", Days.ALL),
            mode = if (o.has("mode")) runCatching { ListeningMode.valueOf(o.getString("mode")) }.getOrNull() else null,
            conversationAwareness = if (o.has("ca")) o.getBoolean("ca") else null,
            eq = if (o.has("eq")) o.getString("eq") else null,
            volume = if (o.has("volume")) o.getInt("volume") else null,
            pairAddress = if (o.has("pair")) o.getString("pair") else null,
        )
    }
}
