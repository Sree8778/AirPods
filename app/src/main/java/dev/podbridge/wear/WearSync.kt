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
                    dataMap.putBoolean("hr", dev.podbridge.data.HeartRateMonitor.isSupported(s.info.modelNumber))
                    dataMap.putString("modes", ModelFeaturesWire.modes(s))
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

internal object ModelFeaturesWire {
    /** Comma-separated noise modes the connected model supports, in the watch's names. */
    fun modes(s: PodState): String = with(dev.podbridge.data.ModelFeatures.of(
        dev.podbridge.data.ModelNames.fromModelNumber(s.info.modelNumber) ?: s.bleModelName,
    )) { modes.joinToString(",") { ExternalControl.modeName(it) } }
}

/**
 * Heart rate on the watch: the watch asks while its heart-rate view is open (and repeats the ask
 * every few seconds); the phone streams readings back and stops if the watch goes quiet.
 */
object WatchHeartRate {
    const val PATH = "/podbridge/hr"
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var holding = false
    private var watchdog: kotlinx.coroutines.Job? = null
    private var publisher: kotlinx.coroutines.Job? = null

    fun onRequest(context: Context, start: Boolean) {
        val app = context.applicationContext
        if (start) {
            if (!holding) {
                holding = true
                dev.podbridge.data.HeartRateMonitor.acquire()
                publisher = main.launch {
                    dev.podbridge.data.HeartRateMonitor.state.collect { publish(app, it) }
                }
            }
            watchdog?.cancel()
            watchdog = main.launch { kotlinx.coroutines.delay(25_000); onRequest(app, false) }
        } else if (holding) {
            holding = false
            watchdog?.cancel(); publisher?.cancel()
            dev.podbridge.data.HeartRateMonitor.release()
        }
    }

    private fun publish(app: Context, hr: dev.podbridge.data.HeartRateState) = io.launch {
        try {
            val req = PutDataMapRequest.create(PATH).apply {
                dataMap.putInt("bpm", if (hr.status == dev.podbridge.data.HeartRateStatus.MEASURING) hr.bpm ?: -1 else -1)
                dataMap.putString("status", hr.status.name)
                dataMap.putLong("time", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(app).putDataItem(req).await()
        } catch (e: Exception) {
            Log.d("WearSync", "heart rate publish skipped: ${e.message}")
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
                cmd == "hr_start" -> WatchHeartRate.onRequest(this@PhoneWearListener, true)
                cmd == "hr_stop" -> WatchHeartRate.onRequest(this@PhoneWearListener, false)
                cmd.startsWith("mode:") -> ExternalControl.modeFromName(cmd.removePrefix("mode:"))?.let {
                    AutomationRunner.run(this@PhoneWearListener, Automation(mode = it), source = "Watch")
                }
            }
        }
    }
}
