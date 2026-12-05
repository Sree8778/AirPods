package dev.podbridge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.podbridge.ui.components.HeroIllustration
import dev.podbridge.ui.components.IconTile
import dev.podbridge.ui.components.PillButton
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

@Composable
fun OnboardingScreen(onContinue: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 28.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(40.dp))
            HeroIllustration(Modifier.fillMaxWidth().height(200.dp), background = p.background)
            Spacer(Modifier.height(24.dp))
            Text("Welcome to PodBridge", style = Type.largeTitle, color = p.label, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            Feature(Icons.Default.Tune, p.accent, "Full Control",
                "Switch noise modes, Conversation Awareness, press-and-hold and more.")
            Feature(Icons.Default.BatteryChargingFull, p.green, "Battery at a Glance",
                "A pop-up when you connect, plus a home-screen widget.")
            Feature(Icons.Default.MyLocation, p.orange, "Never Lose Them",
                "Remember where your AirPods disconnected and find them nearby.")
        }
        Text(
            "PodBridge needs Nearby devices, Location and Notifications. Your data never leaves this phone.",
            style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
        PillButton("Continue", Modifier.padding(bottom = 16.dp), onClick = onContinue)
    }
}

@Composable
private fun Feature(icon: ImageVector, color: Color, title: String, body: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, color)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = Type.headline, color = p.label)
            Text(body, style = Type.subhead, color = p.secondaryLabel)
        }
    }
}
