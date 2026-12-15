package dev.podbridge.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import dev.podbridge.data.PodRepository
import dev.podbridge.eq.EqEngine
import dev.podbridge.eq.EqSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Evaluates triggers and applies automation actions. */
object AutomationRunner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lastFired = ConcurrentHashMap<String, Long>()
    private const val DEBOUNCE_MS = 30_000L

    /** Called by the service when a trigger happens. */
    fun fire(context: Context, type: TriggerType) {
        val now = System.currentTimeMillis()
        AutomationStore.get(context).items.value
            .filter { it.enabled && it.trigger == type && it.hasActions }
            .filter { it.pairAddress == null || it.pairAddress == PodRepository.state.value.deviceAddress }
            .forEach { a ->
                // Fiddling with an AirPod shouldn't re-run in/out rules over and over.
                if (type != TriggerType.CONNECTED && now - (lastFired[a.id] ?: 0L) < DEBOUNCE_MS) return@forEach
                lastFired[a.id] = now
                scope.launch { run(context, a) }
            }
    }

    /** @param source who asked ("Watch", "Other app"); null = a saved automation rule. */
    suspend fun run(context: Context, a: Automation, source: String? = null) {
        PodRepository.log(if (source != null) "$source: ${a.doText()}" else "Automation: ${a.whenText()} → ${a.doText()}")
        a.mode?.let { PodRepository.setListeningMode(it) }
        a.conversationAwareness?.let { PodRepository.setConversationalAwareness(it) }
        a.eq?.let { id ->
            EqSettings.get(context).update { if (id == "off") it.copy(enabled = false) else it.copy(enabled = true, presetId = id) }
            EqEngine.refresh()
        }
        a.volume?.let { pct ->
            val am = context.getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * pct / 100f).toInt().coerceIn(0, max), 0)
        }
    }

    // ───────────── Time triggers ─────────────

    /** (Re)schedule an alarm for every enabled time automation. Call after edits, on boot and after firing. */
    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val store = AutomationStore.get(context)
        val now = System.currentTimeMillis()
        store.items.value.filter { it.trigger == TriggerType.TIME }.forEach { a ->
            val pi = alarmIntent(context, a.id)
            am.cancel(pi)
            if (!a.enabled || !a.hasActions) return@forEach
            val at = nextFireTime(now, a.hour, a.minute, a.days) ?: return@forEach
            // Inexact window: no special alarm permission needed, fires within ~5 minutes.
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 5 * 60_000L, pi)
        }
    }

    fun cancel(context: Context, id: String) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, id))
    }

    private fun alarmIntent(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(
        context, id.hashCode(),
        Intent(context, AutomationAlarmReceiver::class.java).putExtra(AutomationAlarmReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class AutomationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val a = AutomationStore.get(context).get(id)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val s = PodRepository.state.value
                val pairOk = a?.pairAddress == null || a.pairAddress == s.deviceAddress
                if (a != null && a.enabled && s.controlChannelConnected && pairOk) {
                    AutomationRunner.run(context, a)
                } else if (a != null) {
                    android.util.Log.i("PodBridge", "Timed automation skipped: AirPods not connected")
                }
                AutomationRunner.reschedule(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object { const val EXTRA_ID = "id" }
}
