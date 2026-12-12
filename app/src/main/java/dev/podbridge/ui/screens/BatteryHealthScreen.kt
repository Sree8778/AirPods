package dev.podbridge.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podbridge.battery.BatteryAnalysis
import dev.podbridge.battery.BatteryHistory
import dev.podbridge.battery.BudHealth
import dev.podbridge.data.PodRepository
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import java.util.Calendar
import java.util.Locale

@Composable
fun BatteryHealthScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val pair by dev.podbridge.data.Profiles.current.collectAsState()
    val history = remember(pair) { BatteryHistory.get(context) }
    val samples by history.samples.collectAsState()
    val pod by PodRepository.state.collectAsState()
    val report = remember(samples, pod.modelName) { BatteryAnalysis.analyse(samples, pod.modelName) }
    val ready = report.left.healthPercent != null || report.right.healthPercent != null
    var confirmReset by remember { mutableStateOf(false) }

    DetailPage("Battery Health", onBack) {
        // ── Health rings ──
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)
                .clip(RoundedCornerShape(22.dp)).background(p.card).padding(vertical = 22.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (ready) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    HealthRing("Left", report.left) { BudGlyph(Modifier.size(40.dp), left = true) }
                    HealthRing("Right", report.right) { BudGlyph(Modifier.size(40.dp), left = false) }
                }
                Spacer(Modifier.height(14.dp))
                Text("Estimated maximum capacity", style = Type.footnote, color = p.secondaryLabel)
            } else {
                BudGlyph(Modifier.size(70.dp), left = true)
                Spacer(Modifier.height(10.dp))
                Text("Learning Your Battery", style = Type.title3, color = p.label)
                val hours = minOf(report.left.hours, report.right.hours).coerceAtLeast(maxOf(report.left.hours, report.right.hours) * 0.5)
                Text(
                    "Wear your AirPods as usual. An estimate appears after about ${report.minHoursNeeded.toInt()} hours of listening " +
                        "(%.1f h so far).".format(hours),
                    style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { (hours / report.minHoursNeeded).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.7f),
                )
            }
        }

        // ── Details ──
        Section(header = "One Full Charge", footer = "Rated time for ${pod.modelName} with noise control on. Actual time depends on volume, noise mode and calls.") {
            ListRow("Left lasts about", value = report.left.fullChargeHours?.let { hm(it) } ?: "—")
            Divider()
            ListRow("Right lasts about", value = report.right.fullChargeHours?.let { hm(it) } ?: "—")
            Divider()
            ListRow("Rated", value = hm(report.ratedHours))
        }

        Section(header = "Usage") {
            ListRow("Charge Cycles Seen", icon = Icons.Default.Autorenew, iconColor = p.green, value = "%.1f".format(report.cycles))
            Divider(62.dp)
            ListRow("Listening Analysed", icon = Icons.Default.Timer, iconColor = p.accent,
                value = hm((report.left.hours + report.right.hours) / 2))
        }

        // ── 7-day drain chart ──
        Section(header = "Drain, Last 7 Days", footer = "Average battery used per hour of listening. Higher bars mean faster drain.") {
            DrainChart(report.dailyDrain, Modifier.fillMaxWidth().height(150.dp).padding(16.dp))
        }

        Section(
            footer = "Apple doesn't share true battery health with Android, so PodBridge estimates it from how fast your AirPods drain " +
                "while you wear them, compared with their rated listening time. History stays on this phone.",
        ) {
            ListRow("Reset History", titleColor = p.red, onClick = { confirmReset = true })
        }
    }

    if (confirmReset) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmReset = false }, containerColor = p.card,
        title = { Text("Reset battery history?", style = Type.headline, color = p.label) },
        text = { Text("The estimate will start learning again from scratch.", style = Type.subhead, color = p.secondaryLabel) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { history.clear(); confirmReset = false }) { Text("Reset", color = p.red) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = p.accent) } },
    )
}

private fun hm(hours: Double): String {
    val h = hours.toInt()
    val m = ((hours - h) * 60).toInt()
    return if (h == 0) "$m min" else if (m == 0) "$h h" else "$h h $m min"
}

@Composable
private fun HealthRing(label: String, h: BudHealth, center: @Composable () -> Unit) {
    val p = LocalPalette.current
    val pct = h.healthPercent
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BatteryRing(label, pct, charging = false, size = 96.dp, center = center)
        Text(
            when {
                pct == null -> "Not enough data"
                pct >= 80 -> "Normal"
                pct >= 60 -> "Reduced"
                else -> "Worn"
            },
            style = Type.caption,
            color = when {
                pct == null -> p.tertiaryLabel
                pct >= 80 -> p.green
                pct >= 60 -> p.orange
                else -> p.red
            },
        )
    }
}

@Composable
private fun DrainChart(values: List<Double?>, modifier: Modifier) {
    val p = LocalPalette.current
    val max = (values.filterNotNull().maxOrNull() ?: 20.0).coerceAtLeast(10.0)
    val labels = remember {
        val cal = Calendar.getInstance()
        (6 downTo 0).map { back ->
            cal.timeInMillis = System.currentTimeMillis(); cal.add(Calendar.DAY_OF_YEAR, -back)
            cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault())?.take(1) ?: ""
        }
    }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val slot = size.width / values.size
            val barW = slot * 0.5f
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - barW) / 2
                if (v == null) {
                    drawRoundRect(p.fill.copy(alpha = 0.25f), Offset(x, size.height - 4.dp.toPx()), Size(barW, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                } else {
                    val bh = (v / max * size.height).toFloat().coerceAtLeast(4.dp.toPx())
                    drawRoundRect(p.green, Offset(x, size.height - bh), Size(barW, bh), CornerRadius(4.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(
                    l + (values[i]?.let { "\n${it.toInt()}%" } ?: ""), style = Type.caption, color = p.secondaryLabel,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
