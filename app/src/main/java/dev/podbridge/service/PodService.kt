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
import dev.podbridge.bt.AudioConnector
import dev.podbridge.bt.ProximityScanner
import dev.podbridge.data.AppPrefs
import dev.podbridge.data.Battery
import dev.podbridge.data.DeviceInfo
import dev.podbridge.data.FindSettings
import dev.podbridge.data.SwitchSettings
import dev.podbridge.automation.AutomationRunner
import dev.podbridge.automation.ExternalControl
import dev.podbridge.automation.TriggerType
import dev.podbridge.protocol.SmartRouting
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import dev.podbridge.data.SeenReason
import dev.podbridge.protocol.EarState
import dev.podbridge.data.PodRepository
import dev.podbridge.data.PodState
import dev.podbridge.data.features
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
    private lateinit var media: MediaAssist
    private lateinit var calls: CallGestureController
    private val detector = HeadGestureDetector()
    private var currentAddress: String? = null
    private var popupShownThisConnection = false
    private var audioLink: dev.podbridge.bt.AudioLink? = null
    private var audioCheckJob: kotlinx.coroutines.Job? = null
    private var locationJob: kotlinx.coroutines.Job? = null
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
                val state = PodRepository.state.value
                val name = state.deviceName ?: "AirPods"
                // Both pods in the case = put away on purpose (no alert); otherwise they were left behind.
                val putAway = state.earStates?.let { (a, b) -> a == EarState.IN_CASE && b == EarState.IN_CASE } == true
                val movedKnown = state.movedToMac != null || otherHostPlaying(state)
                // Still in your ears when they dropped from this phone = you're wearing them on another
                // device (iPad, Mac). AirPods connected elsewhere advertise weakly, so the radio probe
                // below can miss them; this can't be "left behind" either.
                val now = SystemClock.elapsedRealtime()
                // Worn recently, and not taken out well before the drop. AirPods can report "out" in the
                // last moments of a hand-over to another device, so ignore an "out" in the final 5 s.
                // Both pods back in the case is never a hand-over glitch: they were put away.
                val worn = !putAway && ((state.podsInEar ?: 0) > 0 ||
                    (lastWornAt > 0 && now - lastWornAt < 30 * 60_000L && (lastOutAt < lastWornAt || now - lastOutAt < 5_000)))
                shutdown()
                scope.launch {
                    WidgetSnapshot.markDisconnected(this@PodService)
                    dev.podbridge.wear.WearSync.publish(this@PodService, PodRepository.state.value)
                    // Still right here (strong Bluetooth signal) but no longer connected to us = another
                    // device (iPad, laptop) took them. That's not "left behind".
                    val moved = !putAway && (movedKnown || worn || stillNearby())
                    if (worn && !movedKnown) PodRepository.log("Disconnected while worn: AirPods moved to another device")
                    val reason = when {
                        moved -> SeenReason.MOVED_TO_OTHER_DEVICE
                        putAway -> SeenReason.PUT_AWAY
                        else -> SeenReason.LEFT_BEHIND
                    }
                    LastSeenRecorder.record(this@PodService, name, reason)
                    // Never stop outright: wait quietly so a reconnect (or playing here) is noticed.
                    // Android may refuse to restart a stopped service from the background.
                    enterStandby(name, moved)
                }
            }
            ACTION_USE_HERE -> scope.launch {
                if (!Switcher.useOnThisPhone(this@PodService)) PodRepository.log("Android refused to connect audio")
            }
            ACTION_STOP_STANDBY -> { exitStandby(); stopSelf() }
            else -> if (currentAddress == null && !standby) stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startFor(address: String) {
        startForeground(NOTIF_ID, buildNotification(PodRepository.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        // Already handling these AirPods; but if the control channel gave up, start it again.
        if (address == currentAddress && connection?.isRunning == true) return
        exitStandby()
        shutdown()
        currentAddress = address
        popupShownThisConnection = false
        // Wear history belongs to one pair: a different pair starts fresh.
        if (address != wearHistoryAddress) { lastWornAt = 0L; lastOutAt = 0L; wearHistoryAddress = address }

        val device: BluetoothDevice = getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(address)
        val name = try { device.name } catch (_: SecurityException) { null } ?: "AirPods"
        // Switch to this pair's profile first, so battery history / last seen / EQ use its data.
        dev.podbridge.data.Profiles.onConnected(this, address, name)
        PodRepository.reset()
        PodRepository.update { it.copy(deviceName = name, deviceAddress = address, bluetoothConnected = true) }
        PodRepository.log("Connected to $name")

        scanner = ProximityScanner(this, ::onProximity).also { it.start(lowLatency = false) }
        calls.onRinging = { autoTakeOver("call") }
        calls.start()
        getSystemService(AudioManager::class.java).registerAudioPlaybackCallback(playbackCallback, null)

        connection = AapConnection(
            device = device,
            scope = scope,
            onEvent = { e -> scope.launch { onAapEvent(e) } },
            onStateChange = { connected, error ->
                PodRepository.update { it.copy(controlChannelConnected = connected, controlChannelError = error) }
                PodRepository.log(if (connected) "Control channel open" else "Control channel: ${error ?: "closed"}")
                if (connected) ensureAudio(device)
                if (connected) scope.launch {
                    // No battery report = the AirPods ignored our subscription (common right after a
                    // hand-over). Ask again, so battery, ear detection and settings work.
                    repeat(3) { attempt ->
                        delay(3_000)
                        val st = PodRepository.state.value
                        if (st.batteryExact || !st.controlChannelConnected) return@launch
                        PodRepository.log("No report from AirPods yet; asking again (${attempt + 1})")
                        connection?.subscribe()
                    }
                }
                if (connected) dev.podbridge.eq.EqEngine.setRouteActive(true)
                if (connected) scope.launch {
                    delay(900) // let the first battery report arrive
                    maybeShowPopup()
                    // Automations: "when AirPods connect" (after their own settings have arrived, so ours win)
                    launch { delay(1_500); AutomationRunner.fire(this@PodService, TriggerType.CONNECTED) }
                    // "Move Back" / "Use on This Phone" requested while they were on another device.
                    if (PodRepository.pendingTakeover) {
                        PodRepository.pendingTakeover = false
                        PodRepository.takeOver(SwitchSettings.get(this@PodService).value.selfMac, reverse = true)
                    }
                    // "Play Sound" requested while they were away: play now that they're back.
                    val find = FindSettings.get(this@PodService)
                    if (find.value.soundPending) {
                        find.update { it.copy(soundPending = false) }
                        PodRepository.log("Playing queued Find My sound")
                        FindSound.play(this@PodService)
                    }
                }
            },
        ).also {
            PodRepository.connection = it
            it.start(shouldReconnect = { audioLink?.anyAudioConnected(device) == true })
        }
        requestTileRefresh()

        // Keep "last known location" fresh while connected, like Find My does with your iPhone.
        locationJob = scope.launch {
            delay(20_000)
            while (true) {
                LastSeenRecorder.record(this@PodService, PodRepository.state.value.deviceName ?: name, SeenReason.WHILE_CONNECTED)
                delay(10 * 60_000L)
            }
        }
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
        // Ignore other AirPods (your other pair in its case, other people's): accept only
        // broadcasts from the model connected here. The model number the AirPods report is
        // exact; before it arrives, use what we learned for this pair last time.
        val address = state.deviceAddress ?: return
        val profiles = dev.podbridge.data.Profiles.list.value
        val expected = dev.podbridge.data.ModelNames.bleModelFor(state.info.modelNumber)?.id
            ?: profiles.firstOrNull { it.address == address }?.bleModelId
        if (expected != null) {
            if (info.modelId != expected) return
        } else if (profiles.any { it.address != address && it.bleModelId == info.modelId }) {
            return  // that's one of your other pairs
        }
        // Remember this pair's BLE model (only once it's confirmed by the AirPods themselves),
        // and let Find Nearby ignore other people's AirPods.
        if (state.info.modelNumber != null && expected == info.modelId) {
            dev.podbridge.data.Profiles.setBleModelId(this, address, info.modelId)
            FindSettings.get(this).let { f -> if (f.value.modelId != info.modelId) f.update { it.copy(modelId = info.modelId) } }
        }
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
            is AapEvent.Battery -> {
                PodRepository.update { s ->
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
                recordBattery()
            }
            is AapEvent.EarDetection -> {
                media.autoPauseEnabled = AppPrefs.get(this).value.autoPause
                val before = PodRepository.state.value.podsInEar
                val inEar = media.onEarDetection(e.primary, e.secondary)
                val now = SystemClock.elapsedRealtime()
                if (inEar > 0) lastWornAt = now else lastOutAt = now
                PodRepository.log("Ear packet: ${e.primary} / ${e.secondary} → $inEar in ear")
                PodRepository.update { it.copy(podsInEar = inEar, earStates = e.primary to e.secondary) }
                recordBattery()
                // Automations: "when I put them in" / "when I take them out"
                if (before != null && before == 0 && inEar > 0) AutomationRunner.fire(this, TriggerType.IN_EAR)
                if (before != null && before > 0 && inEar == 0) AutomationRunner.fire(this, TriggerType.OUT_OF_EAR)
            }
            is AapEvent.Control -> {
                PodRepository.update { it.copy(controls = it.controls + (e.identifier to (e.value to e.value2))) }
                if (e.identifier == Control.LISTENING_MODE) {
                    PodRepository.log("AirPods noise mode: ${ListeningMode.of(e.value)?.label ?: "unknown (${e.value})"}")
                    requestTileRefresh()
                }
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
            is AapEvent.ConnectedHosts -> {
                val macs = e.hosts.map { it.mac }
                val sw = SwitchSettings.get(this)
                // Android hides this phone's Bluetooth address; when we're the only host, that host is us.
                if (sw.value.selfMac == null && macs.size == 1) {
                    sw.update { it.copy(selfMac = macs[0]) }
                    PodRepository.log("Learned this phone's address")
                }
                PodRepository.update { it.copy(hosts = macs) }
                val self = sw.value.selfMac
                if (self != null) macs.filter { it != self }.takeIf { it.isNotEmpty() }?.let { others ->
                    PodRepository.recentOtherHosts = (PodRepository.recentOtherHosts + others).toList().takeLast(4).toSet()
                }
                PodRepository.log("Hosts: ${macs.size} connected")
            }
            is AapEvent.AudioSource -> {
                PodRepository.update { it.copy(audioSource = e.mac to e.type) }
                PodRepository.log("Audio source: ${hostLabel(e.mac)} (${e.type})")
                val self = SwitchSettings.get(this).value.selfMac
                if (self != null && e.mac != self && e.type != SmartRouting.AudioType.NONE) {
                    // Another device started playing: step aside gracefully, like Apple devices do.
                    scope.launch { PodRepository.releaseOwnership() }
                    onMovedAway(e.mac)
                }
            }
            is AapEvent.Routing -> {
                val m = e.message
                if (m.deviceType != null) SwitchSettings.get(this).update { it.copy(hostNames = it.hostNames + (m.senderMac to m.deviceType)) }
                PodRepository.log("Routing from ${hostLabel(m.senderMac)}: ownershipToFalse=${m.ownershipToFalse}")
                if (m.ownershipToFalse) {
                    scope.launch { PodRepository.releaseOwnership() }
                    onMovedAway(m.senderMac)
                }
            }
            is AapEvent.StemPress -> PodRepository.log("Stem press type=${e.type} bud=${e.bud}")
            is AapEvent.Unknown -> if (e.opcode == dev.podbridge.protocol.Aap.OP_HEAD_TRACKING && dev.podbridge.data.HeartRateMonitor.onSensorFrame(e.raw)) Unit
                else PodRepository.log("op 0x%02X (%d B): %s".format(e.opcode, e.raw.size, e.raw.toHex().take(60)))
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
                    ExternalControl.broadcastState(this@PodService, PodRepository.state.value)
                    dev.podbridge.data.Profiles.updateFromState(this@PodService, PodRepository.state.value)
                    dev.podbridge.wear.WearSync.publish(this@PodService, PodRepository.state.value)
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
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(s.deviceName ?: "AirPods")
            .setContentText(batteryLine(s) + (s.listeningMode?.let { " · ${it.label}" } ?: ""))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        if (s.controlChannelConnected && s.features.noiseControl) {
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
        val supported = s.features.modes
        buttons.forEach { (id, mode) ->
            v.setViewVisibility(id, if (mode in supported) View.VISIBLE else View.GONE)
            val selected = s.listeningMode == mode
            v.setInt(id, "setBackgroundResource", if (selected) R.drawable.notif_mode_bg_selected else R.drawable.notif_mode_bg)
            v.setTextColor(id, if (selected) Color.WHITE else idle)
            v.setOnClickPendingIntent(id, modeIntent(this, mode))
        }
        return v
    }

    // ───────────── Multi-device switching ─────────────

    private fun otherHostPlaying(s: PodState): Boolean {
        val self = SwitchSettings.get(this).value.selfMac ?: return false
        val (mac, type) = s.audioSource ?: return false
        return mac != self && type != SmartRouting.AudioType.NONE
    }

    private fun hostLabel(mac: String): String {
        val sw = SwitchSettings.get(this).value
        return if (mac == sw.selfMac) "this phone" else sw.hostNames[mac] ?: "another device"
    }

    /** Another device took the AirPods: show "Moved to iPad" with a Move Back button. */
    private fun onMovedAway(mac: String) {
        if (PodRepository.state.value.movedToMac == mac) return
        PodRepository.update { it.copy(movedToMac = mac) }
        val label = SwitchSettings.get(this).value.hostNames[mac] ?: "another device"
        val moveBack = PendingIntent.getActivity(
            this, 7,
            Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_TAKE_OVER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, PodBridgeApp.CHANNEL_SWITCH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${PodRepository.state.value.deviceName ?: "AirPods"} moved to $label")
            .setContentText("Tap Move Back to use them on this phone again.")
            .addAction(0, "Move Back", moveBack)
            .setContentIntent(moveBack)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(SWITCH_NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    /** Automatic switching: take the AirPods back when you play something or get a call here. */
    private fun autoTakeOver(trigger: String) {
        val sw = SwitchSettings.get(this).value
        val enabled = if (trigger == "call") sw.takeoverOnCall else sw.takeoverOnPlay
        if (!enabled) return
        if (standby) {
            // AirPods are on another device: reconnect them to this phone.
            PodRepository.log("Auto switch to this phone ($trigger, from standby)")
            scope.launch { Switcher.useOnThisPhone(this@PodService) }
            return
        }
        val s = PodRepository.state.value
        if (!s.controlChannelConnected) return
        // Already ours and nobody else is playing: nothing to do.
        if (!otherHostPlaying(s) && s.movedToMac == null && s.ownsConnection != false) return
        PodRepository.log("Auto switch to this phone ($trigger)")
        getSystemService(NotificationManager::class.java).cancel(SWITCH_NOTIF_ID)
        scope.launch { PodRepository.takeOver(sw.selfMac, reverse = s.movedToMac != null) }
    }

    private var phonePlaying = false
    private var idleJob: kotlinx.coroutines.Job? = null
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val playing = configs.any {
                it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == AudioAttributes.USAGE_GAME
            }
            if (playing && !phonePlaying) {
                idleJob?.cancel()
                autoTakeOver("play")
            } else if (!playing && phonePlaying && !standby) {
                scheduleIdleRelease()
            }
            phonePlaying = playing
        }
    }

    /**
     * Like Apple devices: once this phone has been quiet for a bit, stop claiming the AirPods so your
     * iPad / Mac can take them automatically when you play something there.
     */
    private fun scheduleIdleRelease() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_RELEASE_MS)
            val audio = getSystemService(AudioManager::class.java)
            val inCall = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
            if (!phonePlaying && !inCall && PodRepository.state.value.controlChannelConnected) {
                PodRepository.releaseOwnership()
                PodRepository.log("Idle: released AirPods so other devices can use them")
            }
        }
    }

    /** After a disconnect: are our AirPods still advertising strongly right next to the phone? */
    private suspend fun stillNearby(): Boolean {
        val modelId = FindSettings.get(this).value.modelId
        var seen = false
        val probe = ProximityScanner(this) { info ->
            if ((modelId == null || info.modelId == modelId) && info.rssi > -75) seen = true
        }
        probe.start(lowLatency = true)
        repeat(16) { if (!seen) delay(500) }
        probe.stop()
        PodRepository.log("After disconnect: AirPods ${if (seen) "still nearby" else "not nearby"}")
        return seen
    }

    // ───────────── Standby: AirPods are on another device ─────────────

    private var standby = false
    /** When the AirPods were last reported in an ear / out of both ears (elapsedRealtime); kept across reconnects. */
    private var lastWornAt = 0L
    private var wearHistoryAddress: String? = null
    private var lastOutAt = 0L
    private var standbyTimeout: kotlinx.coroutines.Job? = null

    private fun enterStandby(name: String, moved: Boolean = true) {
        standby = true
        inStandby = true
        phonePlaying = getSystemService(AudioManager::class.java).isMusicActive
        PodRepository.update { it.copy(bluetoothConnected = false) }
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(SWITCH_NOTIF_ID)
        try { nm.notify(NOTIF_ID, standbyNotification(name, moved)) } catch (_: SecurityException) {}
        getSystemService(AudioManager::class.java).registerAudioPlaybackCallback(playbackCallback, null)
        calls.onRinging = { autoTakeOver("call") }
        calls.start()
        standbyTimeout = scope.launch {
            delay(if (moved) STANDBY_MAX_MS else STANDBY_DISCONNECTED_MS)
            exitStandby()
            stopSelf()
        }
        PodRepository.log(if (moved) "Standby: AirPods are on another device" else "Standby: waiting for AirPods to reconnect")
        requestTileRefresh()
    }

    private fun exitStandby() {
        if (!standby) return
        standby = false
        inStandby = false
        standbyTimeout?.cancel()
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(playbackCallback) }
        calls.stop()
        requestTileRefresh()
    }

    private fun standbyNotification(name: String, moved: Boolean = true): Notification {
        val useHere = PendingIntent.getService(
            this, 20, Intent(this, PodService::class.java).setAction(ACTION_USE_HERE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismiss = PendingIntent.getService(
            this, 21, Intent(this, PodService::class.java).setAction(ACTION_STOP_STANDBY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, PodBridgeApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (moved) "$name are on another device" else "$name disconnected")
            .setContentText(
                if (moved) "Play something here and they'll switch back automatically."
                else "Waiting for them to reconnect. Tap Connect to bring them back now."
            )
            .setContentIntent(open)
            .addAction(0, "Connect to This Phone", useHere)
            .addAction(0, "Dismiss", dismiss)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /** Battery health: log exact levels (from the control channel) for the drain analysis. */
    private fun recordBattery() {
        val s = PodRepository.state.value
        if (!s.batteryExact) return
        dev.podbridge.battery.BatteryHistory.get(this).record(
            dev.podbridge.battery.BatterySample(
                time = System.currentTimeMillis(),
                left = s.left.level ?: -1, right = s.right.level ?: -1, case = s.case.level ?: -1,
                leftCharging = s.left.charging, rightCharging = s.right.charging,
                inEar = s.podsInEar ?: 0,
            )
        )
    }

    // ───────────── Audio link: controls without audio = sound on the speaker ─────────────

    /**
     * A few seconds after the control channel opens, make sure the AirPods' audio is routed here too.
     * If it isn't (and no other device of yours is using them), reconnect the audio; if Android won't,
     * tell the user with a one-tap fix.
     */
    private fun ensureAudio(device: BluetoothDevice) {
        val link = audioLink ?: dev.podbridge.bt.AudioLink(this).also { audioLink = it }
        audioCheckJob?.cancel()
        audioCheckJob = scope.launch {
            delay(3_000)
            repeat(2) {
                val s = PodRepository.state.value
                if (!s.controlChannelConnected || standby) return@launch
                if (link.anyAudioConnected(device)) {
                    getSystemService(NotificationManager::class.java).cancel(NO_AUDIO_NOTIF_ID)
                    return@launch
                }
                if (otherHostPlaying(s) || s.movedToMac != null) return@launch // they're in use elsewhere
                PodRepository.log("Controls connected but audio isn't — connecting audio")
                AudioConnector.connect(this@PodService, device)
                delay(4_000)
            }
            if (!link.anyAudioConnected(device) && !otherHostPlaying(PodRepository.state.value)) {
                PodRepository.log("Audio still not connected — asking the user")
                postNoAudioNotification()
            }
        }
    }

    private fun postNoAudioNotification() {
        val fix = PendingIntent.getActivity(
            this, 30, Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, PodBridgeApp.CHANNEL_SWITCH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${PodRepository.state.value.deviceName ?: "AirPods"} connected without audio")
            .setContentText("Sound is playing from the phone. Tap to fix in Bluetooth settings.")
            .setContentIntent(fix)
            .setAutoCancel(true)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(NO_AUDIO_NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    private fun shutdown() {
        dev.podbridge.eq.EqEngine.setRouteActive(false)
        audioCheckJob?.cancel()
        getSystemService(NotificationManager::class.java).cancel(NO_AUDIO_NOTIF_ID)
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(playbackCallback) }
        locationJob?.cancel()
        locationJob = null
        FindSound.stop()
        connection?.stop()
        connection = null
        PodRepository.connection = null
        dev.podbridge.data.HeartRateMonitor.onConnectionReset()
        PodRepository.clearHeadTrackingClients()
        scanner?.stop()
        scanner = null
        calls.stop()
        media.restoreVolume()
        BatteryPopup.dismiss(this)
        currentAddress = null
        PodRepository.update { it.copy(bluetoothConnected = false, controlChannelConnected = false, headTracking = false) }
        requestTileRefresh()
    }

    private fun requestTileRefresh() {
        TileService.requestListeningState(this, ComponentName(this, NoiseModeTileService::class.java))
    }

    override fun onDestroy() {
        shutdown()
        audioLink?.close()
        audioLink = null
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
        private const val SWITCH_NOTIF_ID = 3
        private const val NO_AUDIO_NOTIF_ID = 4
        private const val IDLE_RELEASE_MS = 15_000L
        private const val STANDBY_MAX_MS = 3 * 60 * 60_000L
        private const val STANDBY_DISCONNECTED_MS = 15 * 60_000L
        const val ACTION_USE_HERE = "dev.podbridge.USE_HERE"
        const val ACTION_STOP_STANDBY = "dev.podbridge.STOP_STANDBY"

        /** True while AirPods are known to be on another device (tile shows "Tap to connect"). */
        @Volatile var inStandby = false

        /** Starts the service if paired AirPods are currently connected and it isn't already handling them. */
        fun startIfAirPodsConnected(context: Context, reason: String) {
            if (PodRepository.state.value.bluetoothConnected) return
            val device = dev.podbridge.bt.AirPodsDetector.connectedAirPods(context) ?: return
            try {
                start(context, device.address)
                android.util.Log.i("EZPair", "Service started ($reason)")
            } catch (e: Exception) {
                android.util.Log.w("EZPair", "Could not start service ($reason)", e)
            }
        }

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
