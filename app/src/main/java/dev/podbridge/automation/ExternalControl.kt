package dev.podbridge.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.podbridge.data.PodState
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.service.Switcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lets Tasker, MacroDroid, Automate etc. control PodBridge with plain broadcast intents.
 * Off unless the user turns on "Allow other apps" — otherwise any installed app could change
 * the AirPods' settings.
 *
 * Send to package dev.podbridge:
 *   dev.podbridge.action.SET_MODE                     extra "mode": off | transparency | adaptive | anc
 *   dev.podbridge.action.SET_CONVERSATION_AWARENESS   extra "enabled": true | false
 *   dev.podbridge.action.SET_EQ                       extra "preset": off | flat | bass_boost | … | personal | custom
 *   dev.podbridge.action.USE_HERE                     bring the AirPods to this phone
 *
 * PodBridge broadcasts dev.podbridge.event.STATE when battery / mode / connection change, with extras
 * connected, left, right, case (percent, -1 unknown), mode.
 */
object ExternalControl {
    const val ACTION_SET_MODE = "dev.podbridge.action.SET_MODE"
    const val ACTION_SET_CA = "dev.podbridge.action.SET_CONVERSATION_AWARENESS"
    const val ACTION_SET_EQ = "dev.podbridge.action.SET_EQ"
    const val ACTION_USE_HERE = "dev.podbridge.action.USE_HERE"
    const val EVENT_STATE = "dev.podbridge.event.STATE"

    fun modeFromName(name: String?): ListeningMode? = when (name?.lowercase()?.trim()) {
        "off" -> ListeningMode.OFF
        "transparency" -> ListeningMode.TRANSPARENCY
        "adaptive" -> ListeningMode.ADAPTIVE
        "anc", "noise_cancellation", "noise cancellation" -> ListeningMode.NOISE_CANCELLATION
        else -> null
    }

    fun modeName(m: ListeningMode?): String = when (m) {
        ListeningMode.OFF -> "off"
        ListeningMode.TRANSPARENCY -> "transparency"
        ListeningMode.ADAPTIVE -> "adaptive"
        ListeningMode.NOISE_CANCELLATION -> "anc"
        null -> "unknown"
    }

    /** Broadcast state for automation apps (only when the user allowed it). */
    fun broadcastState(context: Context, s: PodState) {
        if (!AutomationStore.get(context).allowExternal.value) return
        context.sendBroadcast(
            Intent(EVENT_STATE)
                .putExtra("connected", s.controlChannelConnected)
                .putExtra("left", s.left.level ?: -1)
                .putExtra("right", s.right.level ?: -1)
                .putExtra("case", s.case.level ?: -1)
                .putExtra("mode", modeName(s.listeningMode))
                .putExtra("name", s.deviceName ?: "AirPods")
        )
    }
}

class ExternalControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AutomationStore.get(context).allowExternal.value) {
            Log.i("PodBridge", "Ignored ${intent.action}: 'Allow other apps' is off")
            return
        }
        val a = when (intent.action) {
            ExternalControl.ACTION_SET_MODE ->
                ExternalControl.modeFromName(intent.getStringExtra("mode"))?.let { Automation(mode = it) }
            ExternalControl.ACTION_SET_CA ->
                Automation(conversationAwareness = intent.getBooleanExtra("enabled", true))
            ExternalControl.ACTION_SET_EQ ->
                intent.getStringExtra("preset")?.let { Automation(eq = it.lowercase().trim()) }
            ExternalControl.ACTION_USE_HERE -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Main).launch { try { Switcher.useOnThisPhone(context) } finally { pending.finish() } }
                return
            }
            else -> null
        } ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try { AutomationRunner.run(context, a, source = "Other app") } finally { pending.finish() }
        }
    }
}
