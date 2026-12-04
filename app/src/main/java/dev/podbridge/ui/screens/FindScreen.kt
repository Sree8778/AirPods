package dev.podbridge.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import dev.podbridge.ui.ICloudFind
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podbridge.bt.ProximityScanner
import dev.podbridge.data.LastSeen
import dev.podbridge.data.LastSeenStore
import dev.podbridge.protocol.ProximityInfo
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import java.text.DateFormat
import java.util.Date

@Composable
fun FindScreen(onBack: () -> Unit, openAppSettings: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val store = remember { LastSeenStore.get(context) }
    val entries by store.entries.collectAsState()
    var searching by remember { mutableStateOf(false) }

    DetailPage("Find My", onBack) {
        Section(
            footer = "Opens Apple's Find My website. You sign in with Apple directly — PodBridge never sees your Apple Account password.",
        ) {
            ListRow(
                "Find My on iCloud", icon = Icons.Default.Cloud, iconColor = p.accent,
                subtitle = "See location, play sound, mark as lost",
                onClick = { ICloudFind.open(context) },
                trailing = {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = p.tertiaryLabel, modifier = Modifier.size(20.dp))
                },
            )
        }

        Section(header = "On This Phone") {
            if (searching) NearbyRadar() else Column(
                Modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconTile(Icons.Default.Radar, p.green)
                Spacer(Modifier.height(12.dp))
                Text("Find Nearby", style = Type.title3, color = p.label)
                Text(
                    "Open the case or take an AirPod out so it broadcasts, then move around. The ring fills as you get closer.",
                    style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Divider(0.dp)
            ListRow(if (searching) "Stop Searching" else "Start Searching", titleColor = p.accent, onClick = { searching = !searching })
        }

        Section(
            header = "Last Seen",
            footer = "PodBridge saves a location every time your AirPods disconnect from this phone.",
        ) {
            if (entries.isEmpty()) ListRow("No locations yet", icon = Icons.Default.History, iconColor = p.gray)
            entries.forEachIndexed { i, e ->
                if (i > 0) Divider(62.dp)
                LastSeenRow(e) { openMap(context, e) }
            }
            if (entries.isNotEmpty()) {
                Divider(0.dp)
                ListRow("Clear History", titleColor = p.red, onClick = { store.clear() })
            }
        }

        Section(footer = "Choose \"Allow all the time\" so a location is saved even when the app is closed.") {
            ListRow("Location Access", chevron = true, onClick = openAppSettings)
        }
    }
}

@Composable
private fun LastSeenRow(e: LastSeen, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(e.timeMillis))
    ListRow(
        title = time,
        icon = Icons.Default.Place,
        iconColor = if (e.latitude != null) p.red else p.gray,
        subtitle = if (e.latitude != null) "%.4f, %.4f · ±%.0f m".format(e.latitude, e.longitude, e.accuracyMeters ?: 0f)
        else "Location unavailable",
        chevron = e.latitude != null,
        onClick = if (e.latitude != null) onOpen else null,
    )
}

private fun openMap(context: Context, e: LastSeen) {
    val uri = Uri.parse("geo:${e.latitude},${e.longitude}?q=${e.latitude},${e.longitude}(${Uri.encode(e.deviceName)})")
    try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
}

/** Pulsing radar + proximity ring for the strongest AirPods advert in range. */
@Composable
private fun NearbyRadar() {
    val p = LocalPalette.current
    val context = LocalContext.current
    var best by remember { mutableStateOf<ProximityInfo?>(null) }
    DisposableEffect(Unit) {
        var smoothed: Float? = null
        val scanner = ProximityScanner(context) { info ->
            val s = smoothed?.let { it * 0.7f + info.rssi * 0.3f } ?: info.rssi.toFloat()
            smoothed = s
            best = info.copy(rssi = s.toInt())
        }
        scanner.start(lowLatency = true)
        onDispose { scanner.stop() }
    }
    val pulse = rememberInfiniteTransition(label = "radar")
    val t by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val closeness by animateFloatAsState(
        best?.let { ((it.rssi + 100) / 65f).coerceIn(0.03f, 1f) } ?: 0.03f,
        spring(stiffness = Spring.StiffnessLow), label = "close",
    )

    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                for (k in 0..2) {
                    val f = (t + k / 3f) % 1f
                    drawCircle(p.green.copy(alpha = (1f - f) * 0.35f), r * (0.35f + 0.65f * f), style = Stroke(2.dp.toPx()))
                }
                val stroke = 10.dp.toPx()
                val rr = r * 0.62f
                drawCircle(p.fill, rr, style = Stroke(stroke))
                drawArc(
                    p.green, -90f, 360f * closeness, false,
                    topLeft = Offset(center.x - rr, center.y - rr), size = androidx.compose.ui.geometry.Size(rr * 2, rr * 2),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Text("${(closeness * 100).toInt()}%", style = Type.title2, color = p.label)
        }
        Text(
            best?.let { hint(it.rssi) } ?: "Searching…",
            style = Type.title3, color = p.label, modifier = Modifier.padding(top = 8.dp),
        )
        best?.let { Text("${it.modelName} · ${it.rssi} dBm", style = Type.footnote, color = p.secondaryLabel) }
    }
}

private fun hint(rssi: Int) = when {
    rssi > -45 -> "Right here"
    rssi > -60 -> "Very close"
    rssi > -75 -> "Nearby"
    else -> "Far away"
}
