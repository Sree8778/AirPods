package dev.podbridge.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.podbridge.data.PodRepository
import dev.podbridge.eq.EqBands
import dev.podbridge.eq.EqEngine
import dev.podbridge.eq.EqPresets
import dev.podbridge.eq.EqSettings
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import kotlin.math.ln

@Composable
fun EqualizerScreen(onBack: () -> Unit, openHearingTest: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val pair by dev.podbridge.data.Profiles.current.collectAsState()
    val store = remember(pair) { EqSettings.get(context) }
    val cfg by store.config.collectAsState()
    val apps by EqEngine.apps.collectAsState()
    val pods by PodRepository.state.collectAsState()

    // Re-apply whenever settings change.
    LaunchedEffect(cfg) { EqEngine.refresh() }

    DetailPage("Equalizer", onBack) {
        Section(
            footer = when {
                !cfg.enabled -> "Shape the sound of your AirPods. The equalizer only applies while they're connected."
                !pods.bluetoothConnected -> "Connect your AirPods to hear the equalizer."
                apps.isEmpty() -> "Start playing music. Works with apps that support Android audio effects, like Spotify and YouTube Music. If music was already playing, pause and play again."
                else -> "Active in ${apps.joinToString()}."
            },
        ) {
            ToggleRow("Equalizer", cfg.enabled, onCheckedChange = { on -> store.update { it.copy(enabled = on) } })
        }

        // Curve
        val (left, right) = cfg.gains()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp)
                .clip(RoundedCornerShape(12.dp)).background(p.card).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cfg.displayName(), style = Type.headline, color = if (cfg.enabled) p.label else p.secondaryLabel, modifier = Modifier.weight(1f))
                if (!left.contentEquals(right)) {
                    Legend(p.accent, "Left"); Spacer(Modifier.width(10.dp)); Legend(p.pink, "Right")
                }
            }
            Spacer(Modifier.height(10.dp))
            EqCurve(left, right, enabled = cfg.enabled, modifier = Modifier.fillMaxWidth().height(120.dp))
        }

        // Presets
        Text("PRESETS", style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cfg.hasPersonal) Chip("Personal", cfg.presetId == EqPresets.PERSONAL) { store.update { it.copy(presetId = EqPresets.PERSONAL, enabled = true) } }
            EqPresets.ALL.forEach { preset ->
                Chip(preset.name, cfg.presetId == preset.id) { store.update { it.copy(presetId = preset.id, enabled = true) } }
            }
            Chip("Custom", cfg.presetId == EqPresets.CUSTOM) { store.update { it.copy(presetId = EqPresets.CUSTOM, enabled = true) } }
        }

        // Bands
        Section(header = "Bands", footer = "Drag a band to adjust it; double-tap to reset. Changing a band switches to Custom.") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for (i in 0 until EqBands.COUNT) {
                    BandSlider(
                        label = EqBands.label(i), gain = left[i], enabled = cfg.enabled,
                        onChange = { g ->
                            store.update { c ->
                                val base = if (c.presetId == EqPresets.CUSTOM) c.custom.copyOf() else c.gains().first.copyOf()
                                base[i] = g
                                c.copy(presetId = EqPresets.CUSTOM, custom = base, enabled = true)
                            }
                        },
                    )
                }
            }
        }

        // Personal EQ
        Section(
            header = "Personal EQ",
            footer = if (cfg.hasPersonal) "Measured ${DateUtils.getRelativeTimeSpanString(cfg.personalTakenAt)}. Tuned separately for each ear."
            else "A two-minute listening test tunes the sound to your hearing, separately for each ear.",
        ) {
            ListRow(
                if (cfg.hasPersonal) "Retake Listening Test" else "Take Listening Test",
                icon = Icons.Default.Hearing, iconColor = p.indigo, chevron = true,
                enabled = pods.bluetoothConnected, onClick = openHearingTest,
                subtitle = if (!pods.bluetoothConnected) "Connect your AirPods first" else null,
            )
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = Type.caption, color = p.secondaryLabel)
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.clip(RoundedCornerShape(18.dp))
            .background(if (selected) p.accent else p.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(label, style = Type.subhead, color = if (selected) Color.White else p.label) }
}

/** Smooth response curve on a log-frequency axis, ±12 dB. */
@Composable
fun EqCurve(left: FloatArray, right: FloatArray, enabled: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val lnMin = ln(20f)
        val lnMax = ln(20000f)
        fun x(f: Float) = (ln(f) - lnMin) / (lnMax - lnMin) * w
        fun y(db: Float) = h / 2 - db / EqBands.MAX_DB * (h / 2) * 0.9f
        // grid
        listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
            drawLine(p.separator.copy(alpha = if (db == 0f) 0.9f else 0.35f), Offset(0f, y(db)), Offset(w, y(db)), strokeWidth = 1f)
        }
        fun curve(g: FloatArray, color: Color) {
            val pts = EqBands.CENTERS.mapIndexed { i, f -> Offset(x(f), y(g[i])) }
            val path = Path().apply {
                moveTo(0f, pts.first().y)
                lineTo(pts.first().x, pts.first().y)
                for (k in 0 until pts.size - 1) {
                    val a = pts[k]; val b = pts[k + 1]
                    val mx = (a.x + b.x) / 2
                    cubicTo(mx, a.y, mx, b.y, b.x, b.y)
                }
                lineTo(w, pts.last().y)
            }
            drawPath(path, color.copy(alpha = if (enabled) 1f else 0.35f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        if (!left.contentEquals(right)) curve(right, p.pink)
        curve(left, p.accent)
    }
}

/** Compact vertical slider: drag to set gain, double-tap to reset to 0 dB. */
@Composable
private fun BandSlider(label: String, gain: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    val trackH = 150.dp
    var local by remember(gain) { mutableFloatStateOf(gain) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(30.dp)) {
        Text(if (local > 0) "+%.0f".format(local) else "%.0f".format(local), style = Type.caption, color = p.secondaryLabel)
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.width(30.dp).height(trackH)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(onDragEnd = { onChange(local) }) { change, _ ->
                        val frac = (change.position.y / size.height).coerceIn(0f, 1f)
                        local = (EqBands.MAX_DB - frac * (EqBands.MAX_DB - EqBands.MIN_DB)).let { Math.round(it * 2f) / 2f }
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onDoubleTap = { local = 0f; onChange(0f) })
                },
        ) {
            val cx = size.width / 2
            val trackW = 4.dp.toPx()
            fun yOf(db: Float) = (EqBands.MAX_DB - db) / (EqBands.MAX_DB - EqBands.MIN_DB) * size.height
            drawLine(p.fill, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = trackW, cap = StrokeCap.Round)
            drawLine(
                if (enabled) p.accent else p.gray, Offset(cx, yOf(0f)), Offset(cx, yOf(local)),
                strokeWidth = trackW, cap = StrokeCap.Round,
            )
            drawCircle(Color.Black.copy(alpha = 0.18f), radius = 11.dp.toPx(), center = Offset(cx, yOf(local) + 1.5f))
            drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(cx, yOf(local)))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = Type.caption, color = p.secondaryLabel)
    }
}
