package dev.podbridge.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.podbridge.data.PodRepository
import dev.podbridge.data.SwitchSettings
import dev.podbridge.protocol.SmartRouting
import dev.podbridge.ui.AppActions
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

/**
 * Which of your devices the AirPods are connected to, which one is playing, and a one-tap
 * "Use on This Phone" — the Android side of Apple's automatic switching.
 */
@Composable
fun DevicesSection(actions: AppActions) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val s by PodRepository.state.collectAsState()
    val store = remember { SwitchSettings.get(context) }
    val sw by store.config.collectAsState()

    val playingMac = s.audioSource?.takeIf { it.second != SmartRouting.AudioType.NONE }?.first
    val elsewhere = s.movedToMac ?: playingMac?.takeIf { it != sw.selfMac }
    val onThisPhone = s.controlChannelConnected && elsewhere == null

    Section(
        header = "Devices",
        footer = "Your AirPods move to whichever device you use. On your iPad or Mac, Apple switches automatically; " +
            "on Windows, connect from the laptop's Bluetooth settings.",
    ) {
        // This phone
        ListRow(
            "This Phone", icon = Icons.Default.Smartphone, iconColor = p.green,
            subtitle = Build.MODEL + when {
                onThisPhone && playingMac == sw.selfMac -> " · Playing"
                onThisPhone -> " · Connected"
                s.bluetoothConnected -> " · Connected, not in use"
                else -> " · Not connected"
            },
            trailing = { if (onThisPhone) Icon(Icons.Default.CheckCircle, null, tint = p.green, modifier = Modifier.size(22.dp)) },
        )
        // Other hosts the AirPods report
        s.hosts.filter { it != sw.selfMac }.forEach { mac ->
            val type = dev.podbridge.ui.Demo.name(sw.hostNames[mac])
            Divider(62.dp)
            ListRow(
                type ?: "Another Device", icon = iconFor(type), iconColor = p.gray,
                subtitle = when {
                    playingMac == mac && s.audioSource?.second == SmartRouting.AudioType.CALL -> "On a call"
                    playingMac == mac -> "Playing"
                    else -> "Connected"
                },
                trailing = { if (elsewhere == mac) Icon(Icons.Default.CheckCircle, null, tint = p.accent, modifier = Modifier.size(22.dp)) },
            )
        }
        if (s.hosts.none { it != sw.selfMac } && elsewhere != null) {
            Divider(62.dp)
            ListRow(dev.podbridge.ui.Demo.name(sw.hostNames[elsewhere]) ?: "Another Device", icon = iconFor(sw.hostNames[elsewhere]), iconColor = p.gray, subtitle = "In use")
        }
        if (!onThisPhone) {
            Divider(0.dp)
            ListRow(
                if (s.bluetoothConnected) "Use on This Phone" else "Connect to This Phone",
                titleColor = p.accent, onClick = actions.useOnThisPhone,
            )
        }
    }

    Section(
        header = "Switch Automatically",
        footer = "Take your AirPods back from your other device when you start playing something or get a call on this phone.",
    ) {
        ToggleRow("When Playing on This Phone", sw.takeoverOnPlay, icon = Icons.Default.PlayCircle, iconColor = p.pink,
            onCheckedChange = { on -> store.update { it.copy(takeoverOnPlay = on) } })
        Divider(62.dp)
        ToggleRow("For Calls on This Phone", sw.takeoverOnCall, icon = Icons.Default.Call, iconColor = p.green,
            subtitle = if (!actions.hasPhonePermissions()) "Needs Phone permission" else null,
            onCheckedChange = { on ->
                if (on && !actions.hasPhonePermissions()) actions.requestPhonePermissions { granted ->
                    if (granted) store.update { it.copy(takeoverOnCall = true) }
                } else store.update { it.copy(takeoverOnCall = on) }
            })
    }
}

private fun iconFor(type: String?): ImageVector = when (type) {
    "iPad" -> Icons.Default.Tablet
    "Mac" -> Icons.Default.Laptop
    "iPhone" -> Icons.Default.PhoneIphone
    "Linux", "Android" -> Icons.Default.Devices
    else -> Icons.Default.DevicesOther
}
