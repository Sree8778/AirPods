package dev.podbridge.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import dev.podbridge.automation.Automation
import dev.podbridge.automation.AutomationRunner
import dev.podbridge.automation.ExternalControl
import dev.podbridge.data.PodState
import dev.podbridge.service.Switcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Phone ⇄ watch link over the Wear OS Data Layer.
 *  - State goes to the watch as a data item at [STATE_PATH] (battery, mode, name, connected).
 *  - The watch sends commands as messages at [COMMAND_PATH]: "mode:off|transparency|adaptive|anc", "use_here".
 */
object WearSync {
    const val STATE_PATH = "/podbridge/state"
    const val COMMAND_PATH = "/podbridge/cmd"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun publish(context: Context, s: PodState) {
        val app = context.applicationContext
        scope.launch {
            try {
                val req = PutDataMapRequest.create(STATE_PATH).apply {
                    dataMap.putBoolean("connected", s.controlChannelConnected)
                    dataMap.putString("name", s.deviceName ?: "AirPods")
                    dataMap.putInt("left", s.left.level ?: -1)
                    dataMap.putInt("right", s.right.level ?: -1)
                    dataMap.putInt("case", s.case.level ?: -1)
                    dataMap.putBoolean("leftCharging", s.left.charging)
                    dataMap.putBoolean("rightCharging", s.right.charging)
                    dataMap.putString("mode", ExternalControl.modeName(s.listeningMode))
                    dataMap.putLong("time", System.currentTimeMillis())
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(app).putDataItem(req).await()
            } catch (e: Exception) {
                // No watch / no Play services: nothing to sync.
                Log.d("WearSync", "publish skipped: ${e.message}")
            }
        }
    }
}

/** Receives commands from the watch app. */
class PhoneWearListener : WearableListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearSync.COMMAND_PATH) return
        val cmd = String(event.data, Charsets.UTF_8)
        Log.i("PodBridge", "Watch command: $cmd")
        scope.launch {
            when {
                cmd == "use_here" -> Switcher.useOnThisPhone(this@PhoneWearListener)
                cmd.startsWith("mode:") -> ExternalControl.modeFromName(cmd.removePrefix("mode:"))?.let {
                    AutomationRunner.run(this@PhoneWearListener, Automation(mode = it), source = "Watch")
                }
            }
        }
    }
}
