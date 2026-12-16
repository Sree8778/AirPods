package dev.podbridge.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podbridge.eq.EqPresets
import dev.podbridge.eq.EqSettings
import dev.podbridge.eq.PersonalEq
import dev.podbridge.eq.TestTonePlayer
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private sealed interface TestStage {
    data object Intro : TestStage
    data class Running(val leftEar: Boolean, val freqIndex: Int, val playing: Boolean) : TestStage
    data class Done(val left: FloatArray, val right: FloatArray) : TestStage
}

/**
 * Listening test: for each ear and test frequency, beeps get quieter until you stop hearing them,
 * then louder in small steps until you hear them again. That level is your threshold.
 */
@Composable
fun HearingTestScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val player = remember { TestTonePlayer(context) }
    var stage by remember { mutableStateOf<TestStage>(TestStage.Intro) }
    /** Answer for the current presentation: true = heard, false = didn't hear. */
    var answer by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var started by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { player.end() } }

    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        player.begin()
        delay(800)
        val results = mutableMapOf<Boolean, MutableMap<Int, Float>>(true to mutableMapOf(), false to mutableMapOf())

        suspend fun present(leftEar: Boolean, fi: Int, level: Float): Boolean {
            val waiter = CompletableDeferred<Boolean>()
            answer = waiter
            stage = TestStage.Running(leftEar, fi, playing = true)
            player.beeps(PersonalEq.TEST_FREQS[fi], level, leftEar)
            stage = TestStage.Running(leftEar, fi, playing = false)
            // Wait for "I Hear It" / "I Don't Hear It"; no answer within 4 s counts as not heard.
            val ok = withTimeoutOrNull(4_000) { waiter.await() } ?: false
            answer = null
            delay(350L + (0..450).random()) // irregular gap so you can't anticipate the beeps
            return ok
        }

        for (leftEar in listOf(true, false)) {
            for (fi in PersonalEq.TEST_FREQS.indices) {
                var level = -40f
                while (level > -80f && present(leftEar, fi, level)) level -= 10f   // quieter while heard
                while (level < -5f && !present(leftEar, fi, level)) level += 5f    // louder until heard
                results.getValue(leftEar)[PersonalEq.TEST_FREQS[fi]] = level
            }
        }
        player.end()
        stage = TestStage.Done(PersonalEq.fromThresholds(results.getValue(true)), PersonalEq.fromThresholds(results.getValue(false)))
    }

    DetailPage("Listening Test", onBack, backLabel = "Equalizer") {
        when (val s = stage) {
            TestStage.Intro -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(20.dp))
                BudGlyph(Modifier.size(110.dp), left = true)
                Spacer(Modifier.height(18.dp))
                Text("Personal EQ", style = Type.title2, color = p.label)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Find a quiet place and put both AirPods in. You'll hear soft beeps in one ear at a time. " +
                        "After each set of beeps, tap \"I Hear It\" or \"I Don't Hear It\". Faint counts as heard. " +
                            "It takes about two minutes.",
                    style = Type.body, color = p.secondaryLabel, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                PillButton("Start") { stage = TestStage.Running(true, 0, playing = false); started = true }
            }

            is TestStage.Running -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val total = PersonalEq.TEST_FREQS.size * 2
                val done = (if (s.leftEar) 0 else PersonalEq.TEST_FREQS.size) + s.freqIndex
                LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text(
                    "${if (s.leftEar) "Left" else "Right"} ear · ${PersonalEq.TEST_FREQS[s.freqIndex]} Hz",
                    style = Type.subhead, color = p.secondaryLabel,
                )
                Spacer(Modifier.height(24.dp))
                Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                    Pulse(active = s.playing)
                    BudGlyph(Modifier.size(90.dp), left = s.leftEar)
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    if (s.playing) "Listen…" else "Did you hear the beeps?",
                    style = Type.title3, color = p.label,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("I Don't Hear It", Modifier.weight(1f), color = p.gray) { answer?.complete(false) }
                    PillButton("I Hear It", Modifier.weight(1f)) { answer?.complete(true) }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Answer even while the beeps play. Faint counts as heard.",
                    style = Type.footnote, color = p.tertiaryLabel, textAlign = TextAlign.Center,
                )
            }

            is TestStage.Done -> {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Your Personal EQ", style = Type.title2, color = p.label)
                    Text("Tuned to your hearing, for each ear.", style = Type.subhead, color = p.secondaryLabel)
                }
                Section {
                    Column(Modifier.padding(16.dp)) {
                        EqCurve(s.left, s.right, enabled = true, modifier = Modifier.fillMaxWidth().height(130.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(horizontal = 16.dp)) {
                    PillButton("Use Personal EQ") {
                        EqSettings.get(context).update {
                            it.copy(
                                personalLeft = s.left, personalRight = s.right, personalTakenAt = System.currentTimeMillis(),
                                presetId = EqPresets.PERSONAL, enabled = true,
                            )
                        }
                        onDone()
                    }
                }
            }
        }
    }
}

@Composable
private fun Pulse(active: Boolean) {
    val p = LocalPalette.current
    val t by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2
        if (active) for (k in 0..1) {
            val f = (t + k * 0.5f) % 1f
            drawCircle(p.accent.copy(alpha = (1f - f) * 0.35f), radius = r * (0.45f + 0.55f * f))
        } else drawCircle(p.fill.copy(alpha = 0.25f), radius = r * 0.5f)
    }
}
