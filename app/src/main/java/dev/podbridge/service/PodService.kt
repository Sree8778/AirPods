package dev.podbridge.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.IBinder
import android.view.View
import android.widget.RemoteViews
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import dev.podbridge.PodBridgeApp
import dev.podbridge.R
import dev.podbridge.bt.AapConnection
import dev.podbridge.bt.ProximityScanner
import dev.podbridge.data.AppPrefs
import dev.podbridge.data.Battery
import dev.podbridge.data.DeviceInfo
import dev.podbridge.data.PodRepository
import dev.podbridge.data.PodState
import dev.podbridge.overlay.BatteryPopup
import dev.podbridge.protocol.Aap.toHex
import dev.podbridge.protocol.AapEvent
import dev.podbridge.protocol.BatteryComponent
import dev.podbridge.protocol.BatteryStatus
import dev.podbridge.protocol.Control
import dev.podbridge.protocol.HeadGestureDetector
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.protocol.ProximityInfo
import dev.podbridge.ui.MainActivity
import dev.podbridge.bt.AudioLinkMonitor
import dev.podbridge.protocol.LinkIssue
import dev.podbridge.widget.WidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Runs while the AirPods are connected: holds the AAP control channel open, listens to BLE
 * adverts, reacts to ear detection / conversation / head-tracking events, and keeps the
 * notification, pop-up and widget up to date.
 */
class PodService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var connection: AapConnection? = null
    private var scanner: ProximityScanner? = null
    private var linkMonitor: AudioLinkMonitor? = null
    private var linkAlertShown = false
    private lateinit var media: MediaAssist
    private lateinit var calls: CallGestureController
    private val detector = HeadGestureDetector()
    private var currentAddress: String? = null
    private var popupShownThisConnection = false
    private var lastAngleUpdate = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        media = MediaAssist(this) { PodRepository.log(it) }
        calls = CallGestureController(this, scope)
        observeState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> intent.getStringExtra(EXTRA_ADDRESS)?.let(::startFor)
            ACTION_SET_MODE -> {
                val mode = ListeningMode.of(intent.getIntExtra(EXTRA_MODE, -1))
                if (mode != null) scope.launch { PodRepository.setListeningMode(mode) }
            }
            ACTION_DISCONNECTED -> {
                val name = PodRepository.state.value.deviceName ?: "AirPods"
                shutdown()
                scope.launch {
                    WidgetSnapshot.markDisconnected(this@PodService)
                    LastSeenRecorder.record(this@PodService, name)
                    stopSelf()
                }
            }
            else -> if (currentAddress == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startFor(address: String) {
        startForeground(NOTIF_ID, buildNotification(PodRepository.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        if (address == currentAddress && connection != null) return
        shutdown()
        currentAddress = address
        popupShownThisConnection = false

        val device: BluetoothDevice = getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(address)
        val name = try { device.name } catch (_: SecurityException) { null } ?: "AirPods"
        PodRepository.reset()
        PodRepository.update { it.copy(deviceName = name, deviceAddress = address, bluetoothConnected = true) }
        PodRepository.log("Connected to $name")

        scanner = ProximityScanner(this, ::onProximity).also { it.start(lowLatency = false) }
        linkAlertShown = false
        linkMonitor = AudioLinkMonitor(this, device, scope, podsInEar = { PodRepository.state.value.podsInEar }) { issue ->
            if (PodRepository.state.value.linkIssue != issue) {
                PodRepository.update { it.copy(linkIssue = issue) }
                if (issue != LinkIssue.NONE) PodRepository.log("Link health: ${issue.title}")
            }
            if (issue == LinkIssue.NONE) dismissLinkAlert() else showLinkAlert(issue)
        }.also { it.start() }
        calls.start()

        connection = AapConnection(
            device = device,
            scope = scope,
            onEvent = { e -> scope.launch { onAapEvent(e) } },
            onStateChange = { connected, error ->
                PodRepository.update { it.copy(controlChannelConnected = connected, controlChannelError = error) }
                PodRepository.log(if (connected) "Control channel open" else "Control channel: ${error ?: "closed"}")
                if (connected) scope.launch {
                    delay(900) // let the first battery report arrive
                    maybeShowPopup()
                }
            },
        ).also {
            PodRepository.connection = it
            it.start()
        }
        requestTileRefresh()
    }

    /** Shown once per Bluetooth connection (opening the case is what makes the AirPods connect). */
    private fun maybeShowPopup() {
        if (!AppPrefs.get(this).value.batteryPopup) return
        if (popupShownThisConnection) return
        popupShownThisConnection = true
        BatteryPopup.show(this)
    }

    private fun onProximity(info: ProximityInfo) {
        val state = PodRepository.state.value
        // Only trust strong adverts (our own AirPods are next to the phone) and don't
        // overwrite the exact AAP battery once we have it.
        if (info.rssi < -65) return
        // Note: the BLE "lid open" bit is unreliable on AirPods Pro 3, so it no longer triggers the pop-up.
        PodRepository.update {
            it.copy(
                lastProximity = info,
                bleModelName = info.model?.displayName,
                left = if (state.batteryExact) it.left else Battery(info.leftBattery, info.leftCharging),
                right = if (state.batteryExact) it.right else Battery(info.rightBattery, info.rightCharging),
                case = if (state.batteryExact && it.case.level != null) it.case else Battery(info.caseBattery, info.caseCharging),
            )
        }
    }

    private fun onAapEvent(e: AapEvent) {
        when (e) {
            is AapEvent.Battery -> PodRepository.update { s ->
                var next = s.copy(batteryExact = true)
                e.entries.forEach { b ->
                    val battery = if (b.status == BatteryStatus.DISCONNECTED) Battery(null)
                    else Battery(b.level, b.status == BatteryStatus.CHARGING)
                    next = when (b.component) {
                        BatteryComponent.LEFT -> next.copy(left = battery)
                        BatteryComponent.RIGHT -> next.copy(right = battery)
                        // The case reports "disconnected" while the pods are out; keep the last known level.
                        BatteryComponent.CASE -> if (battery.level == null) next else next.copy(case = battery)
                        BatteryComponent.UNKNOWN -> next
                    }
                }
                next
            }
            is AapEvent.EarDetection -> {
                media.autoPauseEnabled = AppPrefs.get(this).value.autoPause
                val inEar = media.onEarDetection(e.primary, e.secondary)
                PodRepository.update { it.copy(podsInEar = inEar) }
                linkMonitor?.check()
            }
            is AapEvent.Control -> {
                PodRepository.update { it.copy(controls = it.controls + (e.identifier to (e.value to e.value2))) }
                if (e.identifier == Control.LISTENING_MODE) requestTileRefresh()
            }
            is AapEvent.ConversationActivity -> {
                if (PodRepository.state.value.conversationalAwareness != false) media.onConversationActivity(e.level)
            }
            is AapEvent.HeadTracking -> {
                if (!PodRepository.state.value.headTracking) return
                val now = SystemClock.elapsedRealtime()
                PodRepository.lastHeadSampleAt = now
                detector.onSample(e.o2, e.o3, now)?.let { g ->
                    PodRepository.log("Head gesture: $g")
                    PodRepository.emitGesture(g)
                }
                if (now - lastAngleUpdate > 50) {
                    lastAngleUpdate = now
                    PodRepository.update { it.copy(headAngles = detector.lastAngles) }
                }
            }
            is AapEvent.Metadata -> PodRepository.update {
                it.copy(
                    deviceName = e.name ?: it.deviceName,
                    info = DeviceInfo(
                        modelNumber = e.modelNumber, manufacturer = e.manufacturer, serialNumber = e.serialNumber,
                        firmware = e.firmware, leftSerial = e.leftSerial, rightSerial = e.rightSerial,
                    ),
                )
            }
            is AapEvent.StemPress -> PodRepository.log("Stem press type=${e.type} bud=${e.bud}")
            is AapEvent.Unknown -> PodRepository.log("op 0x%02X (%d B): %s".format(e.opcode, e.raw.size, e.raw.toHex().take(60)))
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeState() {
        val nm = getSystemService(NotificationManager::class.java)
        scope.launch {
            PodRepository.state
                .map { NotifKey(it.deviceName, it.left, it.right, it.case, it.listeningMode, it.controlChannelConnected) }
                .distinctUntilChanged()
                .debounce(400)
                .collect { key ->
                    if (currentAddress == null) return@collect
                    try { nm.notify(NOTIF_ID, buildNotification(PodRepository.state.value)) } catch (_: SecurityException) {}
                    WidgetSnapshot.save(
                        this@PodService,
                        WidgetSnapshot(key.name ?: "AirPods", connected = true, left = key.l, right = key.r, case = key.c),
                    )
                }
        }
        // Reset the detector whenever head tracking starts.
        scope.launch {
            PodRepository.state.map { it.headTracking }.distinctUntilChanged().collect { if (it) detector.reset() }
        }
    }

    private data class NotifKey(
        val name: String?, val l: Battery, val r: Battery, val c: Battery, val mode: ListeningMode?, val aap: Boolean,
    )

    private fun buildNotification(s: PodState): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, PodBridgeApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(s.deviceName ?: "AirPods")
            .setContentText(batteryLine(s) + (s.listeningMode?.let { " · ${it.label}" } ?: ""))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        if (s.controlChannelConnected) {
            // Android shows at most 3 action buttons, so use a custom layout with all four modes.
            builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setSubText(s.deviceName ?: "AirPods")
                .setCustomContentView(modeViews(s, showBattery = false))
                .setCustomBigContentView(modeViews(s, showBattery = true))
        }
        return builder.build()
    }

    private fun modeViews(s: PodState, showBattery: Boolean): RemoteViews {
        val v = RemoteViews(packageName, R.layout.notif_modes)
        v.setTextViewText(R.id.battery, batteryLine(s))
        v.setViewVisibility(R.id.battery, if (showBattery) View.VISIBLE else View.GONE)
        val buttons = listOf(
            R.id.mode_off to ListeningMode.OFF,
            R.id.mode_transparency to ListeningMode.TRANSPARENCY,
            R.id.mode_adaptive to ListeningMode.ADAPTIVE,
            R.id.mode_anc to ListeningMode.NOISE_CANCELLATION,
        )
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val idle = if (night) Color.WHITE else Color.BLACK
        buttons.forEach { (id, mode) ->
            val selected = s.listeningMode == mode
            v.setInt(id, "setBackgroundResource", if (selected) R.drawable.notif_mode_bg_selected else R.drawable.notif_mode_bg)
            v.setTextColor(id, if (selected) Color.WHITE else idle)
            v.setOnClickPendingIntent(id, modeIntent(this, mode))
        }
        return v
    }

    private fun shutdown() {
        connection?.stop()
        connection = null
        PodRepository.connection = null
        PodRepository.clearHeadTrackingClients()
        scanner?.stop()
        scanner = null
        linkMonitor?.stop()
        linkMonitor = null
        dismissLinkAlert()
        calls.stop()
        media.restoreVolume()
        BatteryPopup.dismiss(this)
        currentAddress = null
        PodRepository.update { it.copy(bluetoothConnected = false, controlChannelConnected = false, headTracking = false, linkIssue = LinkIssue.NONE) }
        requestTileRefresh()
    }

    /** One heads-up per connection; tapping it opens Bluetooth settings where the user can tap Connect. */
    private fun showLinkAlert(issue: LinkIssue) {
        if (linkAlertShown) return
        linkAlertShown = true
        val open = PendingIntent.getActivity(
            this, 1, Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, PodBridgeApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(issue.title)
            .setContentText("Tap to open Bluetooth settings")
            .setStyle(NotificationCompat.BigTextStyle().bigText(issue.advice))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(LINK_NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    private fun dismissLinkAlert() {
        getSystemService(NotificationManager::class.java).cancel(LINK_NOTIF_ID)
    }

    private fun requestTileRefresh() {
        TileService.requestListeningState(this, ComponentName(this, NoiseModeTileService::class.java))
    }

    override fun onDestroy() {
        shutdown()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "dev.podbridge.START"
        const val ACTION_SET_MODE = "dev.podbridge.SET_MODE"
        const val ACTION_DISCONNECTED = "dev.podbridge.DISCONNECTED"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_MODE = "mode"
        private const val NOTIF_ID = 1
        private const val LINK_NOTIF_ID = 2

        fun start(context: Context, address: String) {
            context.startForegroundService(
                Intent(context, PodService::class.java).setAction(ACTION_START).putExtra(EXTRA_ADDRESS, address)
            )
        }

        fun modeIntent(context: Context, mode: ListeningMode): PendingIntent = PendingIntent.getService(
            context, mode.code,
            Intent(context, PodService::class.java).setAction(ACTION_SET_MODE).putExtra(EXTRA_MODE, mode.code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun batteryLine(s: PodState): String {
            fun f(label: String, b: Battery) = "$label ${b.level?.let { "$it%" } ?: "–"}${if (b.charging) "⚡" else ""}"
            return listOf(f("L", s.left), f("R", s.right), f("Case", s.case)).joinToString("  ")
        }
    }
}
