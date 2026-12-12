package dev.podbridge.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.launch

/** Watch app: battery, noise mode buttons and "Use on Phone". */
class WatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchStore.get(this)
        setContent { MaterialTheme { WatchScreen() } }
    }
}

private val modes = listOf("off" to "Off", "transparency" to "Transparency", "adaptive" to "Adaptive", "anc" to "Noise Cancellation")

@Composable
private fun WatchScreen() {
    val context = LocalContext.current
    val s by WatchStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val list = rememberScalingLazyListState()

    ScalingLazyColumn(state = list, modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Text(s.name, style = MaterialTheme.typography.title3, textAlign = TextAlign.Center) }
        item {
            if (s.connected) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Level("L", s.left, s.leftCharging)
                Level("Case", s.case, false)
                Level("R", s.right, s.rightCharging)
            } else Text("Not connected", color = Color(0xFF8E8E93), modifier = Modifier.padding(vertical = 6.dp))
        }
        modes.forEach { (id, label) ->
            item {
                val active = s.connected && s.mode == id
                Chip(
                    onClick = {
                        PhoneLink.setModeLocally(context, id)
                        scope.launch { PhoneLink.send(context, "mode:$id") }
                    },
                    label = { Text(label) },
                    colors = if (active) ChipDefaults.primaryChipColors(backgroundColor = Color(0xFF0A84FF))
                    else ChipDefaults.secondaryChipColors(),
                    enabled = s.connected,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(
                onClick = { scope.launch { PhoneLink.send(context, "use_here") } },
                label = { Text("Use on Phone") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Level(label: String, v: Int, charging: Boolean) {
    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (v < 0) "–" else "$v%" + if (charging) "⚡" else "", style = MaterialTheme.typography.title3)
        Text(label, style = MaterialTheme.typography.caption2, color = Color(0xFF8E8E93))
    }
}
