package dev.podbridge.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import dev.podbridge.R
import dev.podbridge.data.*
import dev.podbridge.service.FindSound
import dev.podbridge.service.LastSeenRecorder
import dev.podbridge.ui.ICloudFind
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay

@Composable
fun FindScreen(onBack: () -> Unit, openAppSettings: () -> Unit, openNearby: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pair by dev.podbridge.data.Profiles.current.collectAsState()
    val store = remember(pair) { LastSeenStore.get(context) }
    val settings = remember { FindSettings.get(context) }
    val storedEntries by store.entries.collectAsState()
    val entries = dev.podbridge.ui.Demo.lastSeen(storedEntries)
    val cfg by settings.config.collectAsState()
    val pod by PodRepository.state.collectAsState()
    val latest = entries.firstOrNull { it.hasLocation }
    var soundSheet by remember { mutableStateOf(false) }
    var showPlaces by remember { mutableStateOf(false) }

    DetailPage("Find My", onBack) {
        // ── Map + status ──
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)
                .clip(RoundedCornerShape(22.dp)).background(p.card),
        ) {
            Box(Modifier.fillMaxWidth().height(250.dp)) {
                if (latest != null) LastSeenMap(latest, p.dark)
                else Box(Modifier.fillMaxSize().background(p.fill.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Map, null, tint = p.secondaryLabel, modifier = Modifier.size(40.dp))
                        Text("No location yet", style = Type.subhead, color = p.secondaryLabel)
                    }
                }
            }
            Column(Modifier.padding(16.dp)) {
                Text(dev.podbridge.ui.Demo.name(pod.deviceName ?: latest?.deviceName) ?: "AirPods", style = Type.title3, color = p.label)
                Text(statusLine(pod, latest), style = Type.subhead, color = p.secondaryLabel)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionButton("Play Sound", Icons.AutoMirrored.Filled.VolumeUp, p.accent, Modifier.weight(1f)) { soundSheet = true }
                    ActionButton("Directions", Icons.Default.Directions, p.accent, Modifier.weight(1f), enabled = latest != null && !pod.bluetoothConnected) {
                        latest?.let { openDirections(context, it) }
                    }
                    ActionButton("Find", Icons.Default.Radar, p.green, Modifier.weight(1f), onClick = openNearby)
                }
            }
        }

        // ── Notifications ──
        Section(
            header = "Notifications",
            footer = "You'll be notified if you leave your AirPods behind somewhere. No alert when you put them in the case " +
                "or at the places below (within ${TrustedPlace.RADIUS_METERS.toInt()} m).",
        ) {
            ToggleRow(
                "Notify When Left Behind", cfg.notifyWhenLeftBehind, icon = Icons.Default.NotificationsActive, iconColor = p.red,
                onCheckedChange = { on -> settings.update { it.copy(notifyWhenLeftBehind = on) } },
            )
            Divider(62.dp)
            ListRow(
                "Notify Me, Except At", icon = Icons.Default.Home, iconColor = p.orange,
                value = if (cfg.trustedPlaces.isEmpty()) "None" else cfg.trustedPlaces.size.toString(),
                chevron = true, enabled = cfg.notifyWhenLeftBehind, onClick = { showPlaces = !showPlaces },
            )
            AnimatedVisibility(showPlaces && cfg.notifyWhenLeftBehind) {
                Column {
                    cfg.trustedPlaces.forEachIndexed { index, place ->
                        Divider(62.dp)
                        ListRow(dev.podbridge.ui.Demo.placeName(index, place.name), modifier = Modifier.padding(start = 46.dp), trailing = {
                            Icon(Icons.Default.RemoveCircle, "Remove", tint = p.red, modifier = Modifier.size(22.dp)
                                .clickable { settings.update { c -> c.copy(trustedPlaces = c.trustedPlaces - place) } })
                        })
                    }
                    Divider(62.dp)
                    ListRow("Add Current Location", modifier = Modifier.padding(start = 46.dp), titleColor = p.accent, onClick = {
                        scope.launch {
                            val loc = LastSeenRecorder.currentLocation(context) ?: return@launch
                            val name = LastSeenRecorder.reverseGeocode(context, loc) ?: "%.4f, %.4f".format(loc.latitude, loc.longitude)
                            settings.update { c -> c.copy(trustedPlaces = c.trustedPlaces + TrustedPlace(name, loc.latitude, loc.longitude)) }
                        }
                    })
                }
            }
        }

        // ── Lost ──
        Section(
            header = "Mark As Lost",
            footer = "Lost Mode, sounds from the case and Apple's crowd-sourced Find My network are available on Apple's website. " +
                "You sign in with Apple directly — EZ Pair never sees your password.",
        ) {
            ListRow("Activate Lost Mode", icon = Icons.Default.Lock, iconColor = p.red, onClick = { ICloudFind.open(context) },
                trailing = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = p.tertiaryLabel, modifier = Modifier.size(20.dp)) })
            Divider(62.dp)
            ListRow("Find My on iCloud", icon = Icons.Default.Cloud, iconColor = p.accent, onClick = { ICloudFind.open(context) },
                trailing = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = p.tertiaryLabel, modifier = Modifier.size(20.dp)) })
        }

        // ── History ──
        Section(header = "History") {
            val history = entries.take(12)
            if (history.isEmpty()) ListRow("No history yet", icon = Icons.Default.History, iconColor = p.gray)
            history.forEachIndexed { i, e ->
                if (i > 0) Divider(62.dp)
                ListRow(
                    title = e.address ?: if (e.hasLocation) "%.4f, %.4f".format(e.latitude, e.longitude) else "Location unavailable",
                    icon = reasonIcon(e.reason), iconColor = reasonColor(e.reason, p.red, p.green, p.gray, p.accent),
                    subtitle = "${reasonLabel(e.reason)} · ${ago(e.timeMillis)}",
                    chevron = e.hasLocation, onClick = if (e.hasLocation) ({ openDirections(context, e) }) else null,
                )
            }
            if (entries.isNotEmpty()) {
                Divider(0.dp)
                ListRow("Clear History", titleColor = p.red, onClick = { store.clear() })
            }
        }

        Section(footer = "Choose \"Allow all the time\" so the location is saved even when EZ Pair is closed.") {
            ListRow("Location Access", chevron = true, onClick = openAppSettings)
        }
    }

    if (soundSheet) PlaySoundDialog(connected = pod.controlChannelConnected || pod.bluetoothConnected, onDismiss = { soundSheet = false })
}

private fun statusLine(pod: PodState, latest: LastSeen?): String = when {
    pod.bluetoothConnected -> "With you now" + (latest?.address?.let { " · $it" } ?: "")
    latest != null -> (latest.address?.let { "Near $it" } ?: "Last known location") + " · " + ago(latest.timeMillis)
    else -> "No location found"
}

private fun ago(t: Long): String =
    DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

private fun reasonLabel(r: SeenReason) = when (r) {
    SeenReason.PUT_AWAY -> "Put in case"
    SeenReason.LEFT_BEHIND -> "Left behind"
    SeenReason.DISCONNECTED -> "Disconnected"
    SeenReason.WHILE_CONNECTED -> "Seen with you"
    SeenReason.MOVED_TO_OTHER_DEVICE -> "Moved to another device"
}

private fun reasonIcon(r: SeenReason): ImageVector = when (r) {
    SeenReason.PUT_AWAY -> Icons.Default.Inventory2
    SeenReason.LEFT_BEHIND -> Icons.Default.Warning
    SeenReason.DISCONNECTED -> Icons.Default.BluetoothDisabled
    SeenReason.WHILE_CONNECTED -> Icons.Default.Place
    SeenReason.MOVED_TO_OTHER_DEVICE -> Icons.Default.Devices
}

private fun reasonColor(r: SeenReason, red: Color, green: Color, gray: Color, blue: Color) = when (r) {
    SeenReason.PUT_AWAY -> green
    SeenReason.LEFT_BEHIND -> red
    SeenReason.DISCONNECTED -> gray
    SeenReason.WHILE_CONNECTED -> blue
    SeenReason.MOVED_TO_OTHER_DEVICE -> blue
}

private fun openDirections(context: Context, e: LastSeen) {
    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${e.latitude},${e.longitude}&travelmode=walking")
    try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
}

@Composable
private fun ActionButton(
    label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(p.fill.copy(alpha = 0.22f))
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (enabled) color else p.gray), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = Type.footnote, color = if (enabled) p.label else p.tertiaryLabel)
    }
}

/** OpenStreetMap with a pin at the last known location. Dark mode inverts the tiles. */
@Composable
private fun LastSeenMap(e: LastSeen, dark: Boolean) {
    val point = GeoPoint(e.latitude ?: return, e.longitude ?: return)
    AndroidView(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        factory = { ctx ->
            // osmdroid paints outside its own bounds unless a parent clips it.
            android.widget.FrameLayout(ctx).apply {
                clipChildren = true
                clipToOutline = true
                addView(MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    controller.setZoom(17.5)
                    if (dark) overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
                    // Required by OpenStreetMap's licence and tile policy: "© OpenStreetMap contributors".
                    overlays.add(org.osmdroid.views.overlay.CopyrightOverlay(ctx).apply {
                        setTextColor(if (dark) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY)
                    })
                })
            }
        },
        update = { frame ->
            val map = frame.getChildAt(0) as MapView
            map.overlays.removeAll { it is Marker }  // keeps the copyright overlay
            map.overlays.add(Marker(map).apply {
                position = point
                icon = ContextCompat.getDrawable(map.context, R.drawable.ic_map_pin)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setInfoWindow(null)
            })
            map.controller.setCenter(point)
            map.invalidate()
        },
        onRelease = { (it.getChildAt(0) as MapView).onDetach() },
    )
}

/** Play Sound: full-volume chirps through the AirPods with per-side mute, or queue it for later. */
@Composable
private fun PlaySoundDialog(connected: Boolean, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val playing by FindSound.playing.collectAsState()
    val muteL by FindSound.muteLeft.collectAsState()
    val muteR by FindSound.muteRight.collectAsState()

    if (!connected) {
        AlertDialog(
            onDismissRequest = onDismiss, containerColor = p.card,
            title = { Text("AirPods Not Connected", style = Type.headline, color = p.label) },
            text = {
                Text(
                    "EZ Pair can play the sound as soon as your AirPods reconnect to this phone. " +
                        "To play a sound right now, use Find My on iCloud.",
                    style = Type.subhead, color = p.secondaryLabel,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    FindSettings.get(context).update { it.copy(soundPending = true) }
                    onDismiss()
                }) { Text("Play When Connected", style = Type.headline, color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { ICloudFind.open(context); onDismiss() }) { Text("Use iCloud", style = Type.body, color = p.accent) }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { FindSound.stop(); onDismiss() }, containerColor = p.card,
        title = { Text("Play Sound", style = Type.headline, color = p.label) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Take your AirPods out of your ears first. The sound plays at full volume.",
                    style = Type.subhead, color = p.secondaryLabel, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    SideToggle("Left", muted = muteL) { FindSound.muteLeft.value = !muteL }
                    SideToggle("Right", muted = muteR) { FindSound.muteRight.value = !muteR }
                }
                Spacer(Modifier.height(18.dp))
                PillButton(if (playing) "Stop" else "Play", color = if (playing) p.red else p.accent) {
                    if (playing) FindSound.stop() else FindSound.play(context)
                }
            }
        },
        confirmButton = { TextButton(onClick = { FindSound.stop(); onDismiss() }) { Text("Done", style = Type.headline, color = p.accent) } },
    )
}

@Composable
private fun SideToggle(label: String, muted: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val circle = (if (muted) p.fill.copy(alpha = 0.3f) else p.accent.copy(alpha = 0.15f)).compositeOver(p.card)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(circle)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            BudGlyph(Modifier.size(40.dp), left = label == "Left", dim = muted, background = circle)
        }
        Spacer(Modifier.height(6.dp))
        Text(if (muted) "$label muted" else label, style = Type.footnote, color = if (muted) p.secondaryLabel else p.label)
    }
}
