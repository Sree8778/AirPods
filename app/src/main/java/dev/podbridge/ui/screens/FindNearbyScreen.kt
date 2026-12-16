package dev.podbridge.ui.screens

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.podbridge.service.FindSound
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.podbridge.bt.ProximityScanner
import dev.podbridge.data.FindSettings
import dev.podbridge.data.PodRepository
import dev.podbridge.protocol.ProximityInfo
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.delay
import kotlin.math.pow

/**
 * Full-screen "Find Nearby": the screen gets greener and the circle bigger as you approach, with a
 * distance estimate from Bluetooth signal strength and haptic ticks that speed up when you're close.
 * (iPhone uses Ultra Wideband for an arrow; Android phones can't range AirPods, so this is signal-based.)
 */
@Composable
fun FindNearbyScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val modelId = remember { FindSettings.get(context).value.modelId }
    val podState by PodRepository.state.collectAsState()
    val name = dev.podbridge.ui.Demo.name(podState.deviceName) ?: "AirPods"
    val connected = podState.bluetoothConnected
    DisposableEffect(Unit) { onDispose { FindSound.stop() } }
    var best by remember { mutableStateOf<ProximityInfo?>(null) }
    var lastSeenAt by remember { mutableLongStateOf(0L) }
    var smoothed by remember { mutableStateOf<Float?>(null) }

    DisposableEffect(Unit) {
        val scanner = ProximityScanner(context) { info ->
            if (modelId != null && info.modelId != modelId) return@ProximityScanner
            val s = smoothed?.let { it * 0.75f + info.rssi * 0.25f } ?: info.rssi.toFloat()
            smoothed = s
            best = info.copy(rssi = s.toInt())
            lastSeenAt = System.currentTimeMillis()
        }
        scanner.start(lowLatency = true)
        onDispose { scanner.stop() }
    }

    // Lose the signal after 6 s without adverts.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }
    val signal = best?.takeIf { now - lastSeenAt < 6_000 }

    val closenessTarget = signal?.let { ((it.rssi + 95) / 60f).coerceIn(0.05f, 1f) } ?: 0f
    val closeness by animateFloatAsState(closenessTarget, spring(stiffness = Spring.StiffnessVeryLow), label = "close")
    val distance = signal?.let { estimateMeters(it.rssi) }

    // Haptics: interval shrinks from ~1.4 s (far) to ~0.15 s (right here).
    LaunchedEffect(signal != null) {
        val vib = context.getSystemService(Vibrator::class.java) ?: return@LaunchedEffect
        while (signal != null) {
            vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            delay((1400 - 1250 * closeness).toLong().coerceAtLeast(150))
        }
    }

    val pulse = rememberInfiniteTransition(label = "pulse")
    val t by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "t")

    val bgTop = lerp(Color(0xFF101418), Color(0xFF0E7A34), closeness)
    val bgBottom = lerp(Color(0xFF000000), Color(0xFF30D158), closeness)

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        Box(
            Modifier.padding(16.dp).size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                .clickable(onClick = onClose).align(Alignment.TopStart),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }

        val bigSize = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400) 0.75f else 1f
        val radar: @Composable (Modifier) -> Unit = { modifier ->
            Canvas(modifier) {
                val r = size.minDimension / 2
                if (signal == null) {
                    for (k in 0..2) {
                        val f = (t + k / 3f) % 1f
                        drawCircle(Color.White.copy(alpha = (1 - f) * 0.3f), r * f, style = Stroke(2.dp.toPx()))
                    }
                } else {
                    val core = r * (0.18f + 0.62f * closeness)
                    drawCircle(Color.White.copy(alpha = 0.10f), core + r * 0.12f * (1 - t))
                    drawCircle(Color.White.copy(alpha = 0.92f), core)
                }
            }
        }
        val title: @Composable ColumnScope.() -> Unit = {
            Text("Finding", style = Type.subhead, color = Color.White.copy(alpha = 0.7f))
            Text(name, style = Type.title2, color = Color.White, textAlign = TextAlign.Center)
        }
        val info: @Composable ColumnScope.() -> Unit = {
            val big = when {
                signal == null && connected -> "Connected"
                signal == null || distance == null -> "Searching…"
                distance < 0.6 -> "Here"
                distance < 10 -> "%.1f m".format(distance)
                else -> "Far"
            }
            Text(
                big, maxLines = 1, softWrap = false,
                style = TextStyle(fontSize = (if (big.length > 6) 44f else 64f).times(bigSize).sp, fontWeight = FontWeight.Bold, color = Color.White),
            )
            Text(
                when {
                    signal == null && connected -> "Your AirPods are within Bluetooth range.\nPlay a sound to hear where they are."
                    signal == null -> "Open the case or take an AirPod out so it can be found.\nMove around slowly."
                    closeness > 0.85f -> "Right next to you"
                    closeness > 0.6f -> "Very close — look around"
                    closeness > 0.35f -> "Nearby — keep moving"
                    else -> "Weak signal — try another room"
                },
                style = Type.body, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            if (connected) {
                val playing by FindSound.playing.collectAsState()
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = if (playing) 0.9f else 0.2f))
                        .clickable { if (playing) FindSound.stop() else FindSound.play(context) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (playing) "Stop Sound" else "Play Sound", style = Type.headline,
                        color = if (playing) Color.Black else Color.White,
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
            Text(
                "Distance is estimated from Bluetooth signal strength.",
                style = Type.footnote, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center,
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compactHeight = maxHeight < 600.dp
            val tiny = maxHeight < 480.dp   // flip-phone cover screens, split screen
            val radarSize = minOf(maxWidth * 0.5f, 160.dp)
            if (maxWidth > maxHeight && maxWidth >= 560.dp) {
                // Landscape: radar on the left, details on the right.
                Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        radar(Modifier.sizeIn(maxWidth = 320.dp, maxHeight = 320.dp).fillMaxSize().aspectRatio(1f))
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        title()
                        Spacer(Modifier.height(12.dp))
                        Column(Modifier.widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally) { info() }
                    }
                }
            } else {
                if (tiny) {
                    // Small square-ish screens: everything scrolls, smaller radar.
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(52.dp))
                        title()
                        radar(Modifier.padding(vertical = 8.dp).size(radarSize))
                        info()
                    }
                } else Column(
                    Modifier.fillMaxSize().padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(if (compactHeight) 56.dp else 72.dp))
                    title()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        radar(Modifier.sizeIn(maxWidth = 320.dp, maxHeight = 320.dp).fillMaxSize().aspectRatio(1f))
                    }
                    Column(Modifier.widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally) { info() }
                }
            }
        }
    }
}

/** Log-distance path loss: ~-59 dBm at 1 m, indoor exponent ≈ 2.2. */
private fun estimateMeters(rssi: Int): Double = 10.0.pow((-59.0 - rssi) / (10 * 2.2))

private fun lerp(a: Color, b: Color, f: Float) = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = 1f,
)
