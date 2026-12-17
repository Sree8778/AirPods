package dev.podbridge.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podbridge.data.PodRepository
import dev.podbridge.data.features
import dev.podbridge.protocol.Control
import dev.podbridge.protocol.HeadGestureDetector
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Standard pushed page: iOS nav bar + scrolling grouped content. */
@Composable
fun DetailPage(title: String, onBack: () -> Unit, backLabel: String = "AirPods", content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background)) {
        NavBar(title, backLabel, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp),
            content = content,
        )
    }
}

// ───────────────────────────── Press and hold ─────────────────────────────

@Composable
fun PressHoldScreen(onBack: () -> Unit) {
    val s by PodRepository.state.collectAsState()
    val scope = rememberCoroutineScope()
    val (right, left) = s.controls[Control.CLICK_HOLD_MODE] ?: (Control.CLICK_HOLD_NOISE_CONTROL to Control.CLICK_HOLD_NOISE_CONTROL)
    val mask = s.value(Control.LISTENING_MODE_CYCLE) ?: ListeningMode.mask(
        setOf(ListeningMode.NOISE_CANCELLATION, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE)
    )
    val cycle = ListeningMode.fromMask(mask)
    fun setHold(newRight: Int, newLeft: Int) = scope.launch { PodRepository.setControl(Control.CLICK_HOLD_MODE, newRight, newLeft) }

    DetailPage("Press and Hold", onBack) {
        Section(header = "Left AirPod") {
            CheckRow("Noise Control", left == Control.CLICK_HOLD_NOISE_CONTROL) { setHold(right, Control.CLICK_HOLD_NOISE_CONTROL) }
            Divider()
            CheckRow("Voice Assistant", left == Control.CLICK_HOLD_ASSISTANT) { setHold(right, Control.CLICK_HOLD_ASSISTANT) }
        }
        Section(header = "Right AirPod") {
            CheckRow("Noise Control", right == Control.CLICK_HOLD_NOISE_CONTROL) { setHold(Control.CLICK_HOLD_NOISE_CONTROL, left) }
            Divider()
            CheckRow("Voice Assistant", right == Control.CLICK_HOLD_ASSISTANT) { setHold(Control.CLICK_HOLD_ASSISTANT, left) }
        }
        Section(
            header = "Noise Control",
            footer = "Press and hold the stem to cycle between the selected listening modes. Choose at least two.",
        ) {
            val modes = listOf(ListeningMode.OFF, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE, ListeningMode.NOISE_CANCELLATION)
                .filter { it in s.features.modes }
            modes.forEachIndexed { i, m ->
                if (i > 0) Divider()
                CheckRow(m.label, m in cycle) {
                    val next = if (m in cycle) cycle - m else cycle + m
                    if (next.size >= 2) scope.launch { PodRepository.setControl(Control.LISTENING_MODE_CYCLE, ListeningMode.mask(next)) }
                }
            }
        }
    }
}

// ───────────────────────────── Accessibility ─────────────────────────────

@Composable
fun AccessibilityScreen(onBack: () -> Unit) {
    val s by PodRepository.state.collectAsState()
    val scope = rememberCoroutineScope()
    fun set(id: Int, v: Int, v2: Int = 0) = scope.launch { PodRepository.setControl(id, v, v2) }

    DetailPage("Accessibility", onBack) {
        ChoiceSection("Press Speed", listOf("Default", "Slower", "Slowest"), s.value(Control.PRESS_SPEED) ?: 0,
            footer = "Adjust how quickly you need to press the stem for a double or triple press.") { set(Control.PRESS_SPEED, it) }
        ChoiceSection("Press and Hold Duration", listOf("Default", "Shorter", "Shortest"), s.value(Control.PRESS_HOLD_DURATION) ?: 0) {
            set(Control.PRESS_HOLD_DURATION, it)
        }
        Section(footer = "Allow AirPods to use noise cancellation with only one AirPod in your ear.") {
            ToggleRow("Noise Cancellation with One AirPod", s.flag(Control.ONE_BUD_ANC) == true,
                onCheckedChange = { scope.launch { PodRepository.setToggle(Control.ONE_BUD_ANC, it) } })
        }
        Section(header = "Tone Volume", footer = "Adjust the volume of tones played by your AirPods.") {
            var v by remember(s.value(Control.CHIME_VOLUME)) { mutableFloatStateOf((s.value(Control.CHIME_VOLUME) ?: 100).toFloat()) }
            PodSlider(v / 100f, { v = it * 100f }, { set(Control.CHIME_VOLUME, v.toInt(), v.toInt()) }, "15%", "100%")
        }
        Section(header = "Volume Control", footer = "Swipe up or down on the stem to adjust volume.") {
            ToggleRow("Volume Swipe", s.flag(Control.VOLUME_SWIPE) == true,
                onCheckedChange = { scope.launch { PodRepository.setToggle(Control.VOLUME_SWIPE, it) } })
        }
        if (s.flag(Control.VOLUME_SWIPE) == true) {
            ChoiceSection("Volume Swipe Interval", listOf("Default", "Longer", "Longest"), s.value(Control.VOLUME_SWIPE_INTERVAL) ?: 0) {
                set(Control.VOLUME_SWIPE_INTERVAL, it)
            }
        }
    }
}

@Composable
private fun ChoiceSection(header: String, options: List<String>, selected: Int, footer: String? = null, onSelect: (Int) -> Unit) {
    Section(header = header, footer = footer) {
        options.forEachIndexed { i, label ->
            if (i > 0) Divider()
            CheckRow(label, selected == i) { onSelect(i) }
        }
    }
}

// ───────────────────────────── Head gestures ─────────────────────────────

@Composable
fun HeadGesturesScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val s by PodRepository.state.collectAsState()
    var result by remember { mutableStateOf<HeadGestureDetector.Gesture?>(null) }
    var noData by remember { mutableStateOf(false) }
    LaunchedEffect(s.headTracking, s.headAngles == null) {
        noData = false
        if (s.headTracking && s.headAngles == null) { delay(4000); noData = true }
    }

    DisposableEffect(Unit) {
        PodRepository.acquireHeadTracking()
        onDispose { PodRepository.releaseHeadTracking() }
    }
    LaunchedEffect(Unit) {
        PodRepository.gestures.collect { g ->
            result = g
            delay(1800)
            result = null
        }
    }

    DetailPage("Head Gestures", onBack) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
            HeadAvatar(s.headAngles?.pitch ?: 0f, s.headAngles?.yaw ?: 0f)
            AnimatedContent(result, transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() }, label = "result") { g ->
                if (g != null) {
                    val yes = g == HeadGestureDetector.Gesture.NOD
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(if (yes) p.green else p.red),
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (yes) Icons.Default.Check else Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(56.dp)) }
                }
            }
        }
        Text(
            when (result) {
                HeadGestureDetector.Gesture.NOD -> "Yes — that would answer the call"
                HeadGestureDetector.Gesture.SHAKE -> "No — that would decline the call"
                null -> when {
                    noData -> "Your AirPods aren't sending head-tracking data yet"
                    s.headTracking -> "Nod your head yes, or shake it no"
                    else -> "Waiting for your AirPods…"
                }
            },
            style = Type.title3, color = p.label, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        Text(
            "Head tracking stays on only while this page is open, or while a call is ringing.",
            style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
        )
        s.headAngles?.let {
            Text(
                "pitch %.0f°   yaw %.0f°".format(it.pitch, it.yaw),
                style = Type.caption, color = p.tertiaryLabel, fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A minimal head that tilts with your real head movement. */
@Composable
private fun HeadAvatar(pitch: Float, yaw: Float) {
    val p = LocalPalette.current
    val rx by animateFloatAsState(pitch.coerceIn(-35f, 35f), spring(stiffness = Spring.StiffnessMediumLow), label = "rx")
    val ry by animateFloatAsState(yaw.coerceIn(-45f, 45f), spring(stiffness = Spring.StiffnessMediumLow), label = "ry")
    Canvas(
        Modifier.size(170.dp).graphicsLayer { rotationX = -rx; rotationY = ry; cameraDistance = 12f * density }
    ) {
        val r = size.minDimension / 2
        drawCircle(p.card, r)
        drawCircle(p.separator, r, style = Stroke(2.dp.toPx()))
        val eyeY = center.y - r * 0.12f
        drawCircle(p.label, r * 0.07f, Offset(center.x - r * 0.32f, eyeY))
        drawCircle(p.label, r * 0.07f, Offset(center.x + r * 0.32f, eyeY))
        drawArc(
            p.label, 20f, 140f, false,
            topLeft = Offset(center.x - r * 0.35f, center.y - r * 0.05f),
            size = androidx.compose.ui.geometry.Size(r * 0.7f, r * 0.5f), style = Stroke(3.dp.toPx()),
        )
        // AirPods
        drawCircle(p.budShade, r * 0.13f, Offset(center.x - r * 0.98f, center.y))
        drawCircle(p.budShade, r * 0.13f, Offset(center.x + r * 0.98f, center.y))
    }
}

// ───────────────────────────── Diagnostics ─────────────────────────────

@Composable
fun DebugScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val s by PodRepository.state.collectAsState()
    Column(Modifier.fillMaxSize().background(p.background)) {
        NavBar("Diagnostics", "AirPods", onBack)
        val context = androidx.compose.ui.platform.LocalContext.current
        val profiles by dev.podbridge.data.Profiles.list.collectAsState()
        fun report(open: Boolean) {
            val facts = bugReportFacts(context, s)
            val secrets = listOf(s.deviceName, s.deviceAddress, s.info.serialNumber, s.info.leftSerial, s.info.rightSerial) +
                profiles.flatMap { listOf(it.name, it.address) }
            val text = dev.podbridge.diag.BugReport.text(facts, secrets)
            val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("EZ Pair diagnostics", text))
            if (open) {
                android.widget.Toast.makeText(context, "Diagnostics copied", android.widget.Toast.LENGTH_SHORT).show()
                dev.podbridge.ui.Links.open(context, dev.podbridge.diag.BugReport.issueUrl(facts, secrets))
            } else if (android.os.Build.VERSION.SDK_INT < 33) {
                android.widget.Toast.makeText(context, "Diagnostics copied", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        var confirmReport by remember { mutableStateOf(false) }
        if (confirmReport) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReport = false }, containerColor = p.card,
            title = { Text("Report a Bug", style = Type.headline, color = p.label) },
            text = {
                Text(
                    "GitHub may ask you to sign in first. Signing in can clear the details we fill in, so if it does, " +
                        "come back here and tap Report a Bug again.\n\nYour diagnostics are also copied to your " +
                        "clipboard, so you can paste them into any report. GitHub issues are public.",
                    style = Type.subhead, color = p.secondaryLabel,
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmReport = false; report(open = true) }) { Text("Open GitHub", color = p.accent) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmReport = false }) { Text("Cancel", color = p.accent) } },
        )
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
            item {
                Section(footer = "Opens a bug report on GitHub with these details filled in, and copies them to your clipboard. Your name, serial numbers and Bluetooth addresses are removed first. GitHub issues are public.") {
                    ListRow("Report a Bug", icon = androidx.compose.material.icons.Icons.Default.BugReport, iconColor = p.red,
                        titleColor = p.accent, onClick = { confirmReport = true })
                    Divider(inset = 58.dp)
                    ListRow("Copy Diagnostics", icon = androidx.compose.material.icons.Icons.Default.ContentCopy, iconColor = p.gray,
                        titleColor = p.accent, onClick = { report(open = false) })
                }
                Section(header = "Connection") {
                    ListRow("Bluetooth", value = if (s.bluetoothConnected) "Connected" else "Disconnected")
                    Divider()
                    ListRow("Control channel", value = if (s.controlChannelConnected) "Open" else "Closed")
                    s.controlChannelError?.let { Divider(); ListRow("Last error", subtitle = it) }
                    s.info.firmware?.let { Divider(); ListRow("Firmware build", subtitle = it) }
                    s.lastProximity?.let {
                        Divider()
                        ListRow("BLE model", value = "0x%04X · %d dBm".format(it.modelId, it.rssi))
                    }
                }
                Section(header = "Settings reported by AirPods") {
                    s.controls.entries.sortedBy { it.key }.forEachIndexed { i, (id, v) ->
                        if (i > 0) Divider()
                        ListRow("0x%02X".format(id), value = "%d, %d".format(v.first, v.second))
                    }
                }
                Text("EVENT LOG", style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))
            }
            items(s.log) { line ->
                Text(line, style = Type.caption, color = p.label, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 2.dp))
            }
        }
    }
}

/** Facts for a bug report, taken from the app's current state. Personal details are removed later, by [dev.podbridge.diag.BugReport]. */
private fun bugReportFacts(context: android.content.Context, s: dev.podbridge.data.PodState): dev.podbridge.diag.BugReport.Facts {
    val version = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (_: Exception) { "?" }
    val phone = listOf(android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, android.os.Build.MODEL)
        .distinct().joinToString(" ")
    val android = android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")"
    return dev.podbridge.diag.BugReport.Facts(
        appVersion = version,
        phone = phone,
        android = android,
        airPodsModel = if (s.deviceName == null && s.lastProximity == null) null else s.modelName,
        firmware = s.info.firmware,
        bluetoothConnected = s.bluetoothConnected,
        controlChannelOpen = s.controlChannelConnected,
        lastError = s.controlChannelError,
        bleModel = s.lastProximity?.let { "0x%04X".format(it.modelId) },
        controls = s.controls,
        log = s.log,
    )
}
