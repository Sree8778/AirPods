package dev.podbridge.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.HearingDisabled
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.podbridge.data.AppPrefs
import dev.podbridge.data.PodRepository
import dev.podbridge.data.features
import dev.podbridge.data.PodState
import dev.podbridge.protocol.Control
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.ui.AppActions
import dev.podbridge.ui.Route
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext

@Composable
fun HomeScreen(actions: AppActions, navigate: (Route) -> Unit) {
    val p = LocalPalette.current
    val s by PodRepository.state.collectAsState()
    val context = LocalContext.current
    val prefsStore = remember { AppPrefs.get(context) }
    val prefs by prefsStore.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    val live = s.controlChannelConnected
    val scroll = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Compact header fades in once the large title scrolls away (like iOS).
    val headerAlpha by remember {
        derivedStateOf { with(density) { ((scroll.value - 40.dp.toPx()) / 30.dp.toPx()).coerceIn(0f, 1f) } }
    }

    Box(Modifier.fillMaxSize().background(p.background)) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll)
            .statusBarsPadding().navigationBarsPadding().padding(bottom = 32.dp)
    ) {
        val pairs by dev.podbridge.data.Profiles.list.collectAsState()
        val currentPair by dev.podbridge.data.Profiles.current.collectAsState()
        val profile = pairs.firstOrNull { it.address == currentPair }
        val viewingOther = profile != null && s.deviceAddress != null && s.deviceAddress != profile.address
        Spacer(Modifier.height(24.dp))
        LargeTitle(
            dev.podbridge.ui.Demo.name(if (viewingOther || !s.bluetoothConnected) profile?.name ?: s.deviceName ?: "AirPods" else s.deviceName ?: "AirPods")!!,
            when {
                viewingOther -> "Not connected · ${profile?.modelName ?: "AirPods"}"
                live -> "Connected · ${s.modelName}"
                s.bluetoothConnected -> "Connected · limited controls"
                profile?.lastConnected?.let { it > 0 } == true ->
                    "Not connected · last used ${android.text.format.DateUtils.getRelativeTimeSpanString(profile.lastConnected)}"
                else -> "Not connected"
            },
        )
        if (pairs.size > 1) Text(
            "${pairs.size} pairs · Switch",
            style = Type.subhead, color = p.accent,
            modifier = Modifier.padding(start = 20.dp).clip(RoundedCornerShape(6.dp))
                .clickable { navigate(Route.MY_AIRPODS) }.padding(vertical = 4.dp),
        )

        HeroCard(s, profile.takeIf { viewingOther || !s.bluetoothConnected })

        DevicesSection(actions)

        // Only show what these AirPods can do (AirPods 2, 3 and 4 have no noise control, etc.).
        val features = s.features

        // ── Noise control ──
        if (features.noiseControl) Section(header = "Noise Control", enabled = live) {
            IconSegmented(
                segments = listOf(
                    Segment(ListeningMode.OFF, "Off") { Icon(Icons.Outlined.HearingDisabled, null, tint = it) },
                    Segment(ListeningMode.TRANSPARENCY, "Transparency") { Icon(Icons.Outlined.Hearing, null, tint = it) },
                    Segment(ListeningMode.ADAPTIVE, "Adaptive") { Icon(Icons.Outlined.AutoAwesome, null, tint = it) },
                    Segment(ListeningMode.NOISE_CANCELLATION, "Noise\nCancellation") { Icon(Icons.Outlined.Headset, null, tint = it) },
                ).filter { it.value in features.modes },
                selected = s.listeningMode,
                enabled = live,
                onSelect = { m -> scope.launch { PodRepository.setListeningMode(m) } },
            )
            AnimatedVisibility(
                visible = s.listeningMode == ListeningMode.ADAPTIVE,
                enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    Divider()
                    Text("Adaptive Audio", style = Type.body, color = p.label, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
                    var v by remember(s.value(Control.ADAPTIVE_STRENGTH)) { mutableFloatStateOf((s.value(Control.ADAPTIVE_STRENGTH) ?: 50).toFloat()) }
                    PodSlider(
                        value = v / 100f, onValueChange = { v = it * 100f },
                        onValueChangeFinished = { scope.launch { PodRepository.setControl(Control.ADAPTIVE_STRENGTH, v.toInt()) } },
                        startLabel = "More Noise", endLabel = "Less Noise", enabled = live,
                    )
                }
            }
        }

        if (features.conversationAwareness || features.personalisedVolume) Section(
            enabled = live,
            footer = listOfNotNull(
                "Conversation Awareness lowers media and reduces background noise when you start speaking."
                    .takeIf { features.conversationAwareness },
                "Personalised Volume adjusts media in response to your environment.".takeIf { features.personalisedVolume },
            ).joinToString(" "),
        ) {
            if (features.conversationAwareness) ToggleRow(
                "Conversation Awareness", s.conversationalAwareness == true, enabled = live,
                icon = Icons.Default.RecordVoiceOver, iconColor = p.indigo,
                onCheckedChange = { on -> scope.launch { PodRepository.setConversationalAwareness(on) } },
            )
            if (features.conversationAwareness && features.personalisedVolume) Divider(62.dp)
            if (features.personalisedVolume) ToggleRow(
                "Personalised Volume", s.flag(Control.ADAPTIVE_VOLUME) == true, enabled = live,
                icon = Icons.Default.GraphicEq, iconColor = p.pink,
                onCheckedChange = { on -> scope.launch { PodRepository.setToggle(Control.ADAPTIVE_VOLUME, on) } },
            )
        }

        // ── Sound ──
        val pair by dev.podbridge.data.Profiles.current.collectAsState()
        val eq by remember(pair) { dev.podbridge.eq.EqSettings.get(context) }.config.collectAsState()
        Section(header = "Sound") {
            ListRow(
                "Equalizer", icon = Icons.Default.Equalizer, iconColor = p.orange,
                value = if (eq.enabled) eq.displayName() else "Off", chevron = true,
                onClick = { navigate(Route.EQUALIZER) },
            )
            Divider(62.dp)
            val autos by remember { dev.podbridge.automation.AutomationStore.get(context) }.items.collectAsState()
            ListRow(
                "Automations", icon = Icons.Default.AutoMode, iconColor = p.indigo,
                value = autos.count { it.enabled }.takeIf { it > 0 }?.toString() ?: "None", chevron = true,
                onClick = { navigate(Route.AUTOMATIONS) },
            )
            Divider(62.dp)
            ListRow(
                "Battery Health", icon = Icons.Default.BatteryFull, iconColor = p.green, chevron = true,
                onClick = { navigate(Route.BATTERY_HEALTH) },
            )
            if (dev.podbridge.data.HeartRateMonitor.isSupported(s.info.modelNumber)) {
                Divider(62.dp)
                ListRow(
                    "Heart Rate", icon = Icons.Default.Favorite, iconColor = p.red, chevron = true,
                    onClick = { navigate(Route.HEART_RATE) },
                )
            }
        }

        // ── Press and hold ──
        if (features.pressAndHold) Section(header = "Press and Hold AirPods", enabled = live) {
            val (right, left) = s.controls[Control.CLICK_HOLD_MODE] ?: (Control.CLICK_HOLD_NOISE_CONTROL to Control.CLICK_HOLD_NOISE_CONTROL)
            ListRow("Left", value = holdLabel(left), chevron = true, enabled = live, onClick = { navigate(Route.PRESS_HOLD) })
            Divider()
            ListRow("Right", value = holdLabel(right), chevron = true, enabled = live, onClick = { navigate(Route.PRESS_HOLD) })
        }

        // ── Head gestures ──
        if (features.headGestures) Section(header = "Head Gestures", footer = "Nod to accept or shake your head to decline incoming calls.") {
            ToggleRow(
                "Head Gestures", prefs.headGestures, icon = Icons.Default.Face, iconColor = p.teal,
                onCheckedChange = { on ->
                    if (on && !actions.hasPhonePermissions()) {
                        actions.requestPhonePermissions { granted -> if (granted) prefsStore.update { it.copy(headGestures = true) } }
                    } else prefsStore.update { it.copy(headGestures = on) }
                },
            )
            Divider(62.dp)
            ListRow("Try Head Gestures", icon = Icons.Default.PlayArrow, iconColor = p.green, chevron = true,
                enabled = live, onClick = { navigate(Route.HEAD_GESTURES) })
        }

        // ── Phone-side behaviour ──
        Section(
            footer = if (prefs.batteryPopup && !actions.hasOverlayPermission())
                "Battery pop-up needs permission to display over other apps. Tap the switch again to grant it."
            else "Automatic Start lets EZ Pair connect to your AirPods in the background as soon as you put them in.",
        ) {
            ToggleRow(
                "Automatic Ear Detection", prefs.autoPause, icon = Icons.Default.Sensors, iconColor = p.accent,
                subtitle = "Pause when you take an AirPod out",
                onCheckedChange = { on -> prefsStore.update { it.copy(autoPause = on) } },
            )
            Divider(62.dp)
            ToggleRow(
                "Battery Pop-up", prefs.batteryPopup && actions.hasOverlayPermission(), icon = Icons.Default.BatteryChargingFull,
                iconColor = p.green, subtitle = "When you connect or open the case",
                onCheckedChange = { on ->
                    if (on && !actions.hasOverlayPermission()) actions.requestOverlayPermission()
                    prefsStore.update { it.copy(batteryPopup = on) }
                },
            )
            Divider(62.dp)
            ListRow(
                "Automatic Start", icon = Icons.Default.Bluetooth, iconColor = p.accent,
                value = if (actions.companionActive) "On" else "Set Up", chevron = !actions.companionActive,
                onClick = if (actions.companionActive) null else actions.setupCompanion,
            )
        }

        Section {
            ListRow("My AirPods", icon = Icons.Default.Headphones, iconColor = p.gray, chevron = true,
                value = pairs.size.takeIf { it > 0 }?.toString(), onClick = { navigate(Route.MY_AIRPODS) })
            Divider(62.dp)
            ListRow("Find My AirPods", icon = Icons.Default.MyLocation, iconColor = p.green, chevron = true,
                onClick = { navigate(Route.FIND) })
            Divider(62.dp)
            ListRow("Accessibility", icon = Icons.Default.AccessibilityNew, iconColor = p.accent, chevron = true,
                enabled = live, onClick = { navigate(Route.ACCESSIBILITY) })
        }

        // ── About ──
        Section(header = "About") {
            ListRow("Name", value = dev.podbridge.ui.Demo.name(s.deviceName) ?: "—", chevron = live, enabled = live, onClick = { renaming = true })
            Divider()
            ListRow("Model Name", value = s.modelName)
            s.info.modelNumber?.let { Divider(); ListRow("Model Number", value = it) }
            s.info.serialNumber?.let { Divider(); ListRow("Serial Number", value = dev.podbridge.ui.Demo.serial(it)!!) }
        }

        Section(footer = "EZ Pair is free software (GPL-3.0). It isn't affiliated with or endorsed by Apple.") {
            ListRow("Diagnostics", icon = Icons.Default.Terminal, iconColor = p.gray, chevron = true, onClick = { navigate(Route.DEBUG) })
            Divider(62.dp)
            ListRow("Privacy Policy", icon = Icons.Default.PrivacyTip, iconColor = p.gray, chevron = true,
                onClick = { dev.podbridge.ui.Links.open(context, dev.podbridge.ui.Links.PRIVACY) })
            Divider(62.dp)
            ListRow("Source Code and Licences", icon = Icons.Default.Code, iconColor = p.gray, chevron = true,
                onClick = { dev.podbridge.ui.Links.open(context, dev.podbridge.ui.Links.LICENSES) })
        }
    }
        // Status-bar scrim + compact title
        val scrimAlpha = if (scroll.value > 0) 0.96f else 0f
        Column(Modifier.fillMaxWidth().background(p.background.copy(alpha = scrimAlpha))) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = if (headerAlpha > 0f) 44.dp else 0.dp, max = if (headerAlpha > 0f) 80.dp else 0.dp), contentAlignment = Alignment.Center) {
                Text(
                    dev.podbridge.ui.Demo.name(s.deviceName) ?: "AirPods", style = Type.headline, color = p.label, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp).graphicsLayer { alpha = headerAlpha },
                )
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.separator.copy(alpha = headerAlpha)))
        }
    }

    if (renaming) RenameDialog(initial = s.deviceName ?: "", onDismiss = { renaming = false }) { name ->
        scope.launch { PodRepository.rename(name) }
        renaming = false
    }
}

private fun holdLabel(v: Int) = if (v == Control.CLICK_HOLD_ASSISTANT) "Voice Assistant" else "Noise Control"

@Composable
private fun HeroCard(s: PodState, offline: dev.podbridge.data.PairProfile? = null) {
    val p = LocalPalette.current
    val connected = s.bluetoothConnected && offline == null
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp)
            .clip(RoundedCornerShape(22.dp)).background(p.card).padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroIllustration(Modifier.fillMaxWidth().height(190.dp))
        Spacer(Modifier.height(18.dp))
        if (connected && s.features.singleBattery) {
            // AirPods Max: one battery.
            val b = listOf(s.left, s.right, s.case).firstOrNull { it.level != null } ?: s.left
            BatteryRing("Battery", b.level, b.charging) {
                Icon(Icons.Default.Headphones, null, tint = p.label, modifier = Modifier.size(30.dp))
            }
        } else if (connected) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BatteryRing("Left", s.left.level, s.left.charging) { BudGlyph(Modifier.size(30.dp), left = true, dim = s.left.level == null) }
                BatteryRing("Case", s.case.level, s.case.charging) { CaseGlyph(Modifier.size(34.dp), dim = s.case.level == null, charging = s.case.charging) }
                BatteryRing("Right", s.right.level, s.right.charging) { BudGlyph(Modifier.size(30.dp), left = false, dim = s.right.level == null) }
            }
            if (!s.batteryExact) Text(
                "Approximate", style = Type.caption, color = p.tertiaryLabel, modifier = Modifier.padding(top = 10.dp),
            )
        } else if (offline != null && (offline.lastLeft != null || offline.lastRight != null || offline.lastCase != null)) {
            // A pair that isn't connected: show what we last saw, dimmed.
            Row(Modifier.fillMaxWidth().alpha(0.6f), horizontalArrangement = Arrangement.SpaceEvenly) {
                BatteryRing("Left", offline.lastLeft, false) { BudGlyph(Modifier.size(30.dp), left = true) }
                BatteryRing("Case", offline.lastCase, false) { CaseGlyph(Modifier.size(34.dp)) }
                BatteryRing("Right", offline.lastRight, false) { BudGlyph(Modifier.size(30.dp), left = false) }
            }
            Text(
                "Last known · ${android.text.format.DateUtils.getRelativeTimeSpanString(offline.lastConnected)}",
                style = Type.caption, color = p.tertiaryLabel, modifier = Modifier.padding(top = 10.dp),
            )
        } else {
            Text("Not Connected", style = Type.title3, color = p.label)
            Text(
                "Put your AirPods in your ears or open the case\nnear your phone.",
                style = Type.footnote, color = p.secondaryLabel,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Name", style = Type.headline, color = p.label) },
        text = { OutlinedTextField(text, { text = it.take(32) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text("Done", style = Type.headline, color = p.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = Type.body, color = p.accent) } },
    )
}
