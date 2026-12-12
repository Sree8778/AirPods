package dev.podbridge.eq

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Applies the EQ to music apps' audio.
 *
 * Players (Spotify, YouTube Music, most others) broadcast ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
 * with their audio session id when they start playing. We attach a DynamicsProcessing effect
 * (10-band pre-EQ per channel + input trim + limiter) to that session. The effect is only enabled
 * while the AirPods are connected, so the phone speaker is never affected.
 */
object EqEngine {
    private const val TAG = "EqEngine"

    private class Session(val id: Int, val pkg: String?) {
        var effect: DynamicsProcessing? = null
    }

    private val sessions = ConcurrentHashMap<Int, Session>()
    private lateinit var appContext: Context

    @Volatile private var routeActive = false
    @Volatile private var suspended = false

    private val _apps = MutableStateFlow<List<String>>(emptyList())
    /** Friendly names of apps currently being equalised. */
    val apps: StateFlow<List<String>> = _apps

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
            if (id <= 0) return
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    sessions.getOrPut(id) { Session(id, pkg) }
                    Log.i(TAG, "Session $id opened by $pkg")
                    refresh()
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    sessions.remove(id)?.effect?.release()
                    Log.i(TAG, "Session $id closed by $pkg")
                    publish()
                }
            }
        }
    }

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        appContext = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
    }

    /** AirPods connected (EQ applies) or not (EQ bypassed). */
    fun setRouteActive(active: Boolean) {
        routeActive = active
        refresh()
    }

    /** Bypass while the listening test plays its calibrated tones. */
    fun setSuspended(s: Boolean) {
        suspended = s
        refresh()
    }

    /** Re-apply current settings to every known session. */
    fun refresh() {
        if (!::appContext.isInitialized) return
        val cfg = EqSettings.get(appContext).value
        val on = cfg.enabled && routeActive && !suspended
        val (left, right) = cfg.gains()
        sessions.values.forEach { s ->
            try {
                if (on) {
                    val fx = s.effect ?: create(s.id).also { s.effect = it }
                    apply(fx, left, right)
                    fx.enabled = true
                } else {
                    s.effect?.enabled = false
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Session ${s.id} (${s.pkg}) can't be equalised", t)
                s.effect?.release()
                s.effect = null
            }
        }
        publish()
    }

    private fun create(session: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,                       // channels
            true, EqBands.COUNT,     // pre-EQ
            false, 0,                // multi-band compressor
            false, 0,                // post-EQ
            true,                    // limiter
        ).build()
        return DynamicsProcessing(0, session, config)
    }

    private fun apply(fx: DynamicsProcessing, left: FloatArray, right: FloatArray) {
        fx.setPreEqByChannelIndex(0, eq(left))
        fx.setPreEqByChannelIndex(1, eq(right))
        // Trim the input by the biggest boost so loud passages don't clip; the limiter catches the rest.
        val maxBoost = maxOf(left.maxOrNull() ?: 0f, right.maxOrNull() ?: 0f, 0f)
        fx.setInputGainAllChannelsTo(-maxBoost * 0.85f)
        fx.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f))
    }

    private fun eq(gains: FloatArray) = DynamicsProcessing.Eq(true, true, EqBands.COUNT).apply {
        for (i in 0 until EqBands.COUNT) {
            setBand(i, DynamicsProcessing.EqBand(true, EqBands.CUTOFFS[i], gains[i].coerceIn(EqBands.MIN_DB, EqBands.MAX_DB)))
        }
    }

    private fun publish() {
        val pm = appContext.packageManager
        _apps.value = sessions.values.filter { it.effect?.enabled == true }.mapNotNull { it.pkg }.distinct().map { pkg ->
            try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: PackageManager.NameNotFoundException) { pkg }
        }
    }
}
