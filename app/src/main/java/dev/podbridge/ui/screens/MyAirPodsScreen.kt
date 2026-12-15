package dev.podbridge.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.podbridge.data.PairProfile
import dev.podbridge.data.PodRepository
import dev.podbridge.data.Profiles
import dev.podbridge.data.exactModel
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

/** Every pair of AirPods PodBridge knows; pick one to see its battery, history and settings. */
@Composable
fun MyAirPodsScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val list by Profiles.list.collectAsState()
    val current by Profiles.current.collectAsState()
    val pod by PodRepository.state.collectAsState()
    var forgetting by remember { mutableStateOf<PairProfile?>(null) }

    DetailPage("My AirPods", onBack) {
        Section(
            footer = "Each pair keeps its own battery health, Find My history and equalizer (including Personal EQ). " +
                "PodBridge switches automatically when a pair connects; tap one to view it.",
        ) {
            if (list.isEmpty()) ListRow("No AirPods yet", subtitle = "Connect a pair and it will appear here.")
            list.forEachIndexed { i, pair ->
                if (i > 0) Divider(62.dp)
                val connected = pod.bluetoothConnected && pod.deviceAddress == pair.address
                ListRow(
                    pair.name,
                    icon = Icons.Default.Headphones,
                    iconColor = if (connected) p.green else p.gray,
                    subtitle = subtitle(pair, connected),
                    onClick = { Profiles.select(context, pair.address); onBack() },
                    trailing = {
                        if (pair.address == current) Icon(Icons.Default.CheckCircle, "Selected", tint = p.accent, modifier = Modifier.size(22.dp))
                    },
                )
            }
        }

        val currentPair = list.firstOrNull { it.address == current }
        val colors = PodColor.choicesFor(currentPair?.modelName ?: pod.exactModel.takeIf { pod.deviceAddress == current })
        if (currentPair != null && colors.isNotEmpty()) Section(
            header = "Colour",
            footer = "Used for the picture of ${currentPair.name} in PodBridge.",
        ) {
            val selected = currentPair.color ?: colors.first()
            colors.forEachIndexed { i, c ->
                if (i > 0) Divider()
                ListRow(
                    PodColor.ALL[c].name,
                    onClick = { Profiles.setColor(context, currentPair.address, c) },
                    trailing = {
                        if (c == selected) Icon(Icons.Default.CheckCircle, "Selected", tint = p.accent, modifier = Modifier.size(22.dp))
                    },
                )
            }
        }

        val removable = list.filter { !(pod.bluetoothConnected && pod.deviceAddress == it.address) }
        if (removable.isNotEmpty()) Section(header = "Forget a Pair", footer = "Removes that pair's history and settings from PodBridge. It stays paired with your phone.") {
            removable.forEachIndexed { i, pair ->
                if (i > 0) Divider()
                ListRow("Forget ${pair.name}", titleColor = p.red, onClick = { forgetting = pair })
            }
        }
    }

    forgetting?.let { pair ->
        AlertDialog(
            onDismissRequest = { forgetting = null }, containerColor = p.card,
            title = { Text("Forget ${pair.name}?", style = Type.headline, color = p.label) },
            text = { Text("Its battery history, last-seen locations and equalizer settings will be deleted.", style = Type.subhead, color = p.secondaryLabel) },
            confirmButton = { TextButton(onClick = { Profiles.forget(context, pair.address); forgetting = null }) { Text("Forget", color = p.red) } },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text("Cancel", color = p.accent) } },
        )
    }
}

private fun subtitle(pair: PairProfile, connected: Boolean): String {
    val model = pair.modelName ?: "AirPods"
    if (connected) return "$model · Connected"
    val battery = listOfNotNull(
        pair.lastLeft?.let { "L $it%" }, pair.lastRight?.let { "R $it%" }, pair.lastCase?.let { "Case $it%" },
    ).joinToString(" · ")
    val ago = if (pair.lastConnected > 0) DateUtils.getRelativeTimeSpanString(pair.lastConnected).toString() else ""
    return listOf(model, ago, battery).filter { it.isNotBlank() }.joinToString(" · ")
}
