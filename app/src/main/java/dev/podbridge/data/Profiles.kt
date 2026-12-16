package dev.podbridge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A pair of AirPods PodBridge has connected to. */
data class PairProfile(
    val address: String,
    val name: String,
    val modelName: String? = null,
    val lastConnected: Long = 0L,
    val lastLeft: Int? = null,
    val lastRight: Int? = null,
    val lastCase: Int? = null,
    /** Model id these AirPods broadcast over BLE; used to ignore other pairs' broadcasts. */
    val bleModelId: Int? = null,
    /** Colour picked for the 3D picture (AirPods Max come in several); index into PodColors, or null. */
    val color: Int? = null,
    /** Model picked by hand in My AirPods (for when detection fails); wins over the detected one. */
    val userModel: String? = null,
)

/**
 * Every pair of AirPods you use gets its own profile. The *current* pair is the connected one, or the
 * one you picked in "My AirPods"; per-pair stores (battery history, last seen, EQ) read and write the
 * current pair's data.
 */
object Profiles {
    private const val PREFS = "profiles"
    /** Stores whose data is kept separately for each pair. */
    val PER_PAIR_STORES = listOf("battery_history", "last_seen", "eq")

    private val _list = MutableStateFlow<List<PairProfile>>(emptyList())
    val list: StateFlow<List<PairProfile>> = _list
    private val _current = MutableStateFlow<String?>(null)
    val current: StateFlow<String?> = _current
    private var loaded = false

    /** SharedPreferences file name for [base] belonging to pair [address] (legacy name when null). */
    fun prefsName(base: String, address: String?) = if (address == null) base else "${base}_${address.replace(":", "")}"

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _list.value = try {
            val arr = JSONArray(sp.getString("list", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PairProfile(
                    address = o.getString("address"), name = o.optString("name", "AirPods"),
                    modelName = o.optString("model").ifBlank { null }, lastConnected = o.optLong("last", 0L),
                    lastLeft = o.optInt("l", -1).takeIf { it >= 0 }, lastRight = o.optInt("r", -1).takeIf { it >= 0 },
                    lastCase = o.optInt("c", -1).takeIf { it >= 0 },
                    bleModelId = o.optInt("ble", -1).takeIf { it >= 0 },
                    color = o.optInt("color", -1).takeIf { it >= 0 },
                    userModel = o.optString("um").ifBlank { null },
                )
            }
        } catch (_: Exception) { emptyList() }
        _current.value = sp.getString("current", null) ?: _list.value.maxByOrNull { it.lastConnected }?.address
    }

    /** A pair connected: make it current, create its profile (moving pre-profile data to the very first pair). */
    fun onConnected(context: Context, address: String, name: String) {
        init(context)
        val isFirstEver = _list.value.isEmpty()
        if (_list.value.none { it.address == address } && isFirstEver) migrateLegacy(context, address)
        upsert(context, (_list.value.firstOrNull { it.address == address } ?: PairProfile(address, name))
            .copy(name = name, lastConnected = System.currentTimeMillis()))
        select(context, address)
    }

    /** Remember model and last battery so a disconnected pair can still show them. */
    fun updateFromState(context: Context, s: PodState) {
        val address = s.deviceAddress ?: return
        val p = _list.value.firstOrNull { it.address == address } ?: return
        val next = p.copy(
            name = s.deviceName ?: p.name,
            // Keep a model we learned before rather than dropping back to a generic "AirPods".
            modelName = s.exactModel ?: p.modelName ?: s.modelName,
            lastLeft = s.left.level ?: p.lastLeft, lastRight = s.right.level ?: p.lastRight, lastCase = s.case.level ?: p.lastCase,
            lastConnected = System.currentTimeMillis(),
        )
        if (next != p) upsert(context, next)
    }

    fun select(context: Context, address: String) {
        _current.value = address
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("current", address).apply()
    }

    /** Forget a pair and delete its data. */
    fun forget(context: Context, address: String) {
        PER_PAIR_STORES.forEach { context.getSharedPreferences(prefsName(it, address), Context.MODE_PRIVATE).edit().clear().apply() }
        _list.value = _list.value.filter { it.address != address }
        save(context)
        if (_current.value == address) {
            _current.value = _list.value.maxByOrNull { it.lastConnected }?.address
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("current", _current.value).apply()
        }
    }

    fun currentProfile(): PairProfile? = _list.value.firstOrNull { it.address == _current.value }

    fun setBleModelId(context: Context, address: String, id: Int) {
        val p = _list.value.firstOrNull { it.address == address } ?: return
        if (p.bleModelId != id) upsert(context, p.copy(bleModelId = id))
    }

    /** Model picked for this pair in My AirPods; null goes back to automatic detection. */
    fun userModelFor(address: String?): String? = address?.let { a -> _list.value.firstOrNull { it.address == a }?.userModel }

    fun setUserModel(context: Context, address: String, model: String?) {
        val p = _list.value.firstOrNull { it.address == address } ?: return
        if (p.userModel != model) upsert(context, p.copy(userModel = model, modelName = model ?: p.modelName))
    }

    fun setColor(context: Context, address: String, color: Int?) {
        val p = _list.value.firstOrNull { it.address == address } ?: return
        if (p.color != color) upsert(context, p.copy(color = color))
    }

    private fun upsert(context: Context, p: PairProfile) {
        _list.value = (_list.value.filter { it.address != p.address } + p).sortedByDescending { it.lastConnected }
        save(context)
    }

    private fun save(context: Context) {
        val arr = JSONArray()
        _list.value.forEach { p ->
            arr.put(JSONObject().put("address", p.address).put("name", p.name).put("model", p.modelName ?: "")
                .put("last", p.lastConnected).put("l", p.lastLeft ?: -1).put("r", p.lastRight ?: -1).put("c", p.lastCase ?: -1).put("ble", p.bleModelId ?: -1).put("color", p.color ?: -1).put("um", p.userModel ?: ""))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
    }

    /** Data saved before profiles existed belongs to the first pair that connects. */
    private fun migrateLegacy(context: Context, address: String) {
        PER_PAIR_STORES.forEach { base ->
            val legacy = context.getSharedPreferences(base, Context.MODE_PRIVATE)
            val all = legacy.all
            if (all.isEmpty()) return@forEach
            val target = context.getSharedPreferences(prefsName(base, address), Context.MODE_PRIVATE).edit()
            all.forEach { (k, v) ->
                when (v) {
                    is String -> target.putString(k, v)
                    is Boolean -> target.putBoolean(k, v)
                    is Int -> target.putInt(k, v)
                    is Long -> target.putLong(k, v)
                    is Float -> target.putFloat(k, v)
                }
            }
            target.apply()
            legacy.edit().clear().apply()
        }
    }
}
