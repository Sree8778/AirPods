package dev.podbridge.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podbridge.data.HeartRateMonitor
import dev.podbridge.data.HeartRateStatus
import dev.podbridge.data.PodRepository
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

/** Live heart rate from AirPods Pro 3. The sensor runs only while this page is open. */
@Composable
fun HeartRateScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val hr by HeartRateMonitor.state.collectAsState()
    val pod by PodRepository.state.collectAsState()
    DisposableEffect(Unit) {
        HeartRateMonitor.acquire()
        onDispose { HeartRateMonitor.release() }
    }

    DetailPage("Heart Rate", onBack) {
        // ── Live reading ──
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)
                .clip(RoundedCornerShape(22.dp)).background(p.card).padding(vertical = 26.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val measuring = hr.status == HeartRateStatus.MEASURING && hr.bpm != null
            // Beats in time with the measured pulse.
            val beatMs = ((60_000 / (hr.bpm ?: 60)).coerceIn(270, 2_000)) / 2
            val beat = rememberInfiniteTransition(label = "beat")
            val pulse by beat.animateFloat(
                1f, if (measuring) 1.14f else 1f,
                infiniteRepeatable(tween(beatMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
            )
            Icon(
                Icons.Default.Favorite, null, tint = if (measuring) p.red else p.tertiaryLabel,
                modifier = Modifier.size(54.dp).scale(pulse),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (measuring) "${hr.bpm}" else "--",
                    style = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Bold, color = p.label),
                )
                Text("BPM", style = Type.headline, color = p.secondaryLabel, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
            }
            Text(
                when (hr.status) {
                    HeartRateStatus.IDLE, HeartRateStatus.STARTING -> "Starting the heart-rate sensor…"
                    HeartRateStatus.MEASURING -> "Measuring"
                    HeartRateStatus.NO_READING -> "No reading yet. Wear both AirPods snugly and stay still for a moment."
                    HeartRateStatus.NOT_CONNECTED -> "Connect your AirPods Pro 3 to measure heart rate."
                    HeartRateStatus.UNSUPPORTED ->
                        if (HeartRateMonitor.isSupported(pod.info.modelNumber)) "These AirPods didn't start the heart-rate sensor. Try again after reconnecting them."
                        else "Heart rate needs AirPods Pro 3. ${pod.modelName} don't have a heart-rate sensor."
                },
                style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
            )
            if (hr.status == HeartRateStatus.NO_READING || hr.status == HeartRateStatus.UNSUPPORTED && HeartRateMonitor.isSupported(pod.info.modelNumber)) {
                Spacer(Modifier.height(14.dp))
                PillButton("Try Again", Modifier.widthIn(max = 240.dp)) { HeartRateMonitor.retry() }
            }
        }

        // ── Graph and summary ──
        if (hr.samples.size >= 2) {
            Section(header = "Last ${(hr.samples.size / 60.0).let { if (it < 1) "${hr.samples.size} seconds" else "%.0f minutes".format(it) }}") {
                HeartRateChart(hr.samples, Modifier.fillMaxWidth().height(150.dp).padding(16.dp))
                Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("Low", hr.samples.min())
                    Stat("Average", hr.samples.average().toInt())
                    Stat("High", hr.samples.max())
                }
            }
        }

        Text(
            "Measured by the sensors in your AirPods Pro 3 while you wear them. The sensor runs only while this " +
                "page is open. Readings are estimates for fitness use, not for medical purposes. Experimental: Apple " +
                "doesn't document this, so a firmware update could change it.",
            style = Type.footnote, color = p.secondaryLabel,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 18.dp),
        )
    }
}

@Composable
private fun Stat(label: String, value: Int) {
    val p = LocalPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = Type.title2, color = p.label)
        Text(label, style = Type.footnote, color = p.secondaryLabel)
    }
}

@Composable
private fun HeartRateChart(samples: List<Int>, modifier: Modifier) {
    val p = LocalPalette.current
    val lo = (samples.min() - 5).coerceAtLeast(30)
    val hi = (samples.max() + 5).coerceAtLeast(lo + 20)
    Canvas(modifier) {
        val step = size.width / (samples.size - 1).coerceAtLeast(1)
        fun y(v: Int) = size.height * (1f - (v - lo).toFloat() / (hi - lo))
        // light guide lines
        for (k in 0..2) {
            val gy = size.height * k / 2f
            drawLine(p.separator, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
        }
        val path = Path()
        samples.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(i * step, y(v)) }
        drawPath(path, p.red, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(p.red, 4.dp.toPx(), Offset((samples.size - 1) * step, y(samples.last())))
    }
}
