package dev.podbridge.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Watch app: battery, noise mode buttons, heart rate and "Use on Phone". */
class WatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchStore.get(this)
        setContent {
            MaterialTheme(colors = WatchColors) {
                var heart by rememberSaveable { mutableStateOf(false) }
                if (heart) {
                    BackHandler { heart = false }
                    HeartRateView()
                } else WatchScreen(onHeartRate = { heart = true })
            }
        }
    }
}

// Apple-like system colours, used across the watch app and tile.
internal object WatchPalette {
    val blue = Color(0xFF0A84FF)
    val green = Color(0xFF30D158)
    val orange = Color(0xFFFF9F0A)
    val red = Color(0xFFFF453A)
    val pink = Color(0xFFFF375F)
    val gray = Color(0xFF8E8E93)
    val track = Color(0xFF2C2C2E)
    val surface = Color(0xFF26262A)
}

private val WatchColors = Colors(
    primary = WatchPalette.blue,
    onPrimary = Color.White,
    surface = WatchPalette.surface,
    onSurface = Color.White,
    onSurfaceVariant = WatchPalette.gray,
)

internal data class ModeInfo(val id: String, val label: String, val short: String, @DrawableRes val icon: Int)

internal val MODES = listOf(
    ModeInfo("off", "Off", "Off", R.drawable.ic_mode_off),
    ModeInfo("transparency", "Transparency", "Transparency", R.drawable.ic_mode_transparency),
    ModeInfo("adaptive", "Adaptive", "Adaptive", R.drawable.ic_mode_adaptive),
    ModeInfo("anc", "Noise Cancellation", "Noise Cancel", R.drawable.ic_mode_anc),
)

/** Screens under ~200 dp wide (40/41 mm watches) get a slightly smaller layout. */
@Composable
private fun isSmallWatch() = LocalConfiguration.current.screenWidthDp < 200

@Composable
private fun WatchScreen(onHeartRate: () -> Unit) {
    val context = LocalContext.current
    val s by WatchStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val list = rememberScalingLazyListState()
    val small = isSmallWatch()

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = list) },
    ) {
        ScalingLazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    s.shortName, style = MaterialTheme.typography.title3, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
            item {
                if (s.connected) Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val ring = if (small) 40.dp else 46.dp
                    BatteryRing("Left", s.left, s.leftCharging, ring)
                    BatteryRing("Case", s.case, false, ring)
                    BatteryRing("Right", s.right, s.rightCharging, ring)
                } else Column(
                    Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(R.drawable.ic_earbuds), null, tint = WatchPalette.gray, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (s.time == 0L) "Open PodBridge on your phone" else "AirPods not connected",
                        style = MaterialTheme.typography.caption1, color = WatchPalette.gray, textAlign = TextAlign.Center,
                    )
                }
            }

            val modes = MODES.filter { s.modes?.contains(it.id) ?: true }
            if (modes.isNotEmpty()) {
                item { ListHeader { Text("Noise Control", color = WatchPalette.gray) } }
                modes.forEach { m ->
                    item {
                        val active = s.connected && s.mode == m.id
                        Chip(
                            onClick = {
                                PhoneLink.setModeLocally(context, m.id)
                                scope.launch { PhoneLink.send(context, "mode:${m.id}") }
                            },
                            label = {
                                Text(if (small) m.short else m.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            icon = {
                                Icon(painterResource(m.icon), null, modifier = Modifier.size(ChipDefaults.IconSize))
                            },
                            colors = if (active) ChipDefaults.primaryChipColors(
                                backgroundColor = WatchPalette.blue, contentColor = Color.White, iconColor = Color.White,
                            ) else ChipDefaults.secondaryChipColors(
                                backgroundColor = WatchPalette.surface, iconColor = WatchPalette.gray,
                            ),
                            enabled = s.connected,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(4.dp)) }
            if (s.heartRate) item {
                Chip(
                    onClick = onHeartRate,
                    label = { Text("Heart Rate") },
                    icon = { Icon(painterResource(R.drawable.ic_heart), null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(backgroundColor = WatchPalette.surface, iconColor = WatchPalette.pink),
                    enabled = s.connected,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Chip(
                    onClick = { scope.launch { PhoneLink.send(context, "use_here") } },
                    label = { Text("Use on Phone", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = { Text("Move audio to your phone", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(painterResource(R.drawable.ic_phone), null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(backgroundColor = WatchPalette.surface, iconColor = WatchPalette.blue),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

internal fun batteryColor(v: Int, charging: Boolean): Color = when {
    charging -> WatchPalette.green
    v in 0..10 -> WatchPalette.red
    v in 11..20 -> WatchPalette.orange
    else -> WatchPalette.green
}

/** A battery ring with the percentage inside and a label underneath. */
@Composable
private fun BatteryRing(label: String, v: Int, charging: Boolean, size: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = if (v < 0) 0f else v / 100f,
                modifier = Modifier.fillMaxSize(),
                startAngle = 0f, endAngle = 360f,
                indicatorColor = batteryColor(v, charging),
                trackColor = WatchPalette.track,
                strokeWidth = 4.dp,
            )
            Text(
                if (v < 0) "–" else "$v",
                fontSize = if (size < 44.dp) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (charging) Icon(
                painterResource(R.drawable.ic_bolt), "Charging", tint = WatchPalette.green, modifier = Modifier.size(11.dp),
            )
            Text(label, style = MaterialTheme.typography.caption3, color = if (charging) WatchPalette.green else WatchPalette.gray)
        }
    }
}

/** Live heart rate from AirPods Pro 3, measured by the phone while this view is open. */
@Composable
private fun HeartRateView() {
    val context = LocalContext.current
    val r by WatchHeart.reading.collectAsState()
    DisposableEffect(Unit) {
        val job = MainScope().launch {
            while (true) {   // keep asking: the phone stops on its own if the watch goes quiet
                PhoneLink.send(context, "hr_start")
                delay(10_000)
            }
        }
        onDispose {
            job.cancel()
            WatchHeart.clear()
            MainScope().launch { PhoneLink.send(context, "hr_stop") }
        }
    }
    val measuring = r.bpm > 0
    val beat = rememberInfiniteTransition(label = "beat")
    val pulse by beat.animateFloat(
        1f, if (measuring) 1.15f else 1f,
        infiniteRepeatable(
            tween(((60_000 / r.bpm.coerceAtLeast(40)) / 2).coerceIn(150, 750)),
            RepeatMode.Reverse,
        ), label = "pulse",
    )
    Scaffold(timeText = { TimeText() }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painterResource(R.drawable.ic_heart), null,
                    tint = if (measuring) WatchPalette.pink else WatchPalette.gray,
                    modifier = Modifier.size(if (isSmallWatch()) 30.dp else 36.dp).scale(pulse),
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(if (measuring) "${r.bpm}" else "--", style = MaterialTheme.typography.display2)
                    if (measuring) {
                        Spacer(Modifier.width(4.dp))
                        Text("BPM", style = MaterialTheme.typography.caption1, color = WatchPalette.gray,
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                }
                Text(
                    when (r.status) {
                        "MEASURING" -> "AirPods Pro 3"
                        "NO_READING" -> "Wear both AirPods snugly"
                        "NOT_CONNECTED" -> "AirPods not connected"
                        "UNSUPPORTED" -> "Needs AirPods Pro 3"
                        else -> "Starting…"
                    },
                    style = MaterialTheme.typography.caption2, color = WatchPalette.gray, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            }
        }
    }
}
