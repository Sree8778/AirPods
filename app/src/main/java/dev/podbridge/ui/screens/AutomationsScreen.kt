package dev.podbridge.ui.screens

import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.podbridge.automation.Automation
import dev.podbridge.automation.AutomationRunner
import dev.podbridge.automation.AutomationStore
import dev.podbridge.automation.Days
import dev.podbridge.automation.ExternalControl
import dev.podbridge.automation.TriggerType
import dev.podbridge.eq.EqPresets
import dev.podbridge.eq.EqSettings
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.Type

private fun triggerIcon(t: TriggerType): ImageVector = when (t) {
    TriggerType.CONNECTED -> Icons.Default.BluetoothConnected
    TriggerType.IN_EAR -> Icons.Default.Hearing
    TriggerType.OUT_OF_EAR -> Icons.Default.HearingDisabled
    TriggerType.TIME -> Icons.Default.Schedule
}

@Composable
fun AutomationsScreen(onBack: () -> Unit, edit: (String?) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val store = remember { AutomationStore.get(context) }
    val items by store.items.collectAsState()
    val external by store.allowExternal.collectAsState()

    DetailPage("Automations", onBack) {
        Section(
            footer = if (items.isEmpty()) "Automations change your AirPods' settings for you — when they connect, when you put them in, or at a set time."
            else "Timed automations run within a few minutes of the set time, if your AirPods are connected.",
        ) {
            items.forEachIndexed { i, a ->
                if (i > 0) Divider(62.dp)
                ListRow(
                    a.whenText(), icon = triggerIcon(a.trigger), iconColor = if (a.enabled) p.accent else p.gray,
                    subtitle = a.doText(), onClick = { edit(a.id) },
                    trailing = {
                        PodSwitch(a.enabled, { on ->
                            store.upsert(a.copy(enabled = on)); AutomationRunner.reschedule(context)
                        })
                    },
                )
            }
            if (items.isNotEmpty()) Divider(0.dp)
            ListRow("New Automation", icon = Icons.Default.Add, iconColor = p.green, titleColor = p.accent, onClick = { edit(null) })
        }

        // Suggestions stay visible until each one has been added (matching trigger + actions).
        val suggestions = listOf(
            Triple("Noise Cancellation when I put them in", Icons.Default.Hearing,
                Automation(trigger = TriggerType.IN_EAR, mode = ListeningMode.NOISE_CANCELLATION)),
            Triple("Transparency and Podcast EQ when they connect", Icons.Default.BluetoothConnected,
                Automation(trigger = TriggerType.CONNECTED, mode = ListeningMode.TRANSPARENCY, eq = "spoken")),
            Triple("Quieter Late Night sound at 10 PM", Icons.Default.Bedtime,
                Automation(trigger = TriggerType.TIME, hour = 22, minute = 0, eq = "late_night", volume = 40)),
        ).filter { (_, _, template) -> items.none { it.sameRuleAs(template) } }

        if (suggestions.isNotEmpty()) Section(header = "Suggestions", footer = "Tap + to add one. You can edit it afterwards.") {
            suggestions.forEachIndexed { i, (title, icon, template) ->
                if (i > 0) Divider(62.dp)
                Suggestion(title, icon) {
                    store.upsert(template.copy(id = java.util.UUID.randomUUID().toString()))
                    if (template.trigger == TriggerType.TIME) AutomationRunner.reschedule(context)
                }
            }
        }

        Section(
            header = "Tasker & Other Apps",
            footer = "Lets Tasker, MacroDroid and similar apps change modes and EQ and receive battery updates. " +
                "Leave this off unless you use one: any app on your phone could then control your AirPods " +
                "and read their battery level and noise mode.",
        ) {
            ToggleRow("Allow Other Apps", external, icon = Icons.Default.Extension, iconColor = p.indigo,
                onCheckedChange = { store.setAllowExternal(it) })
        }
        if (external) Section(header = "Intents", footer = "Tap one to copy it. Send it as a broadcast to package dev.podbridge.") {
            IntentRow(ExternalControl.ACTION_SET_MODE, "extra mode = off | transparency | adaptive | anc")
            Divider()
            IntentRow(ExternalControl.ACTION_SET_CA, "extra enabled = true | false")
            Divider()
            IntentRow(ExternalControl.ACTION_SET_EQ, "extra preset = off | flat | bass_boost | vocal | personal …")
            Divider()
            IntentRow(ExternalControl.ACTION_USE_HERE, "bring the AirPods to this phone")
            Divider()
            IntentRow(ExternalControl.EVENT_STATE, "received: connected, left, right, case, mode")
        }
    }
}

@Composable
private fun Suggestion(title: String, icon: ImageVector, onAdd: () -> Unit) {
    val p = LocalPalette.current
    ListRow(title, icon = icon, iconColor = p.teal, onClick = onAdd,
        trailing = { androidx.compose.material3.Icon(Icons.Default.AddCircle, "Add", tint = p.green, modifier = Modifier.size(24.dp)) })
}

@Composable
private fun IntentRow(action: String, help: String) {
    val p = LocalPalette.current
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clickable {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("intent", action))
            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
        }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(action, style = Type.footnote, color = p.label, fontFamily = FontFamily.Monospace)
        Text(help, style = Type.caption, color = p.secondaryLabel)
    }
}

// ───────────────────────────── Editor ─────────────────────────────

@Composable
fun AutomationEditScreen(id: String?, onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val store = remember { AutomationStore.get(context) }
    val pair by dev.podbridge.data.Profiles.current.collectAsState()
    val hasPersonal = remember(pair) { EqSettings.get(context).value.hasPersonal }
    var a by remember { mutableStateOf(id?.let { store.get(it) } ?: Automation()) }

    fun save() {
        store.upsert(a)
        AutomationRunner.reschedule(context)
        onBack()
    }

    DetailPage(if (id == null) "New Automation" else "Edit Automation", onBack, backLabel = "Automations") {
        Section(header = "When") {
            TriggerType.entries.forEachIndexed { i, t ->
                if (i > 0) Divider()
                CheckRow(t.label, a.trigger == t) { a = a.copy(trigger = t) }
            }
        }
        if (a.trigger == TriggerType.TIME) Section {
            ListRow("Time", value = "%d:%02d %s".format(if (a.hour % 12 == 0) 12 else a.hour % 12, a.minute, if (a.hour < 12) "AM" else "PM"),
                chevron = true, onClick = {
                    TimePickerDialog(context, { _, h, m -> a = a.copy(hour = h, minute = m) }, a.hour, a.minute, false).show()
                })
            Divider()
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (d in 0..6) {
                    val on = a.days and (1 shl d) != 0
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(if (on) p.accent else p.fill.copy(alpha = 0.3f))
                            .clickable { a = a.copy(days = a.days xor (1 shl d)) },
                        contentAlignment = Alignment.Center,
                    ) { Text(Days.SHORT[d], style = Type.headline, color = if (on) Color.White else p.secondaryLabel) }
                }
            }
        }

        Text("DO", style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(start = 32.dp, top = 22.dp))
        ChoiceGroup("Noise Control", listOf<Pair<String, ListeningMode?>>(
            "Don't change" to null, "Off" to ListeningMode.OFF, "Transparency" to ListeningMode.TRANSPARENCY,
            "Adaptive" to ListeningMode.ADAPTIVE, "Noise Cancellation" to ListeningMode.NOISE_CANCELLATION,
        ), a.mode) { a = a.copy(mode = it) }

        ChoiceGroup("Conversation Awareness", listOf<Pair<String, Boolean?>>(
            "Don't change" to null, "On" to true, "Off" to false,
        ), a.conversationAwareness) { a = a.copy(conversationAwareness = it) }

        val eqOptions = buildList<Pair<String, String?>> {
            add("Don't change" to null); add("Off" to "off")
            if (hasPersonal) add("Personal" to EqPresets.PERSONAL)
            EqPresets.ALL.forEach { add(it.name to it.id) }
        }
        ChoiceGroup("Equalizer", eqOptions, a.eq) { a = a.copy(eq = it) }

        val pairs by dev.podbridge.data.Profiles.list.collectAsState()
        if (pairs.size > 1 || a.pairAddress != null) {
            ChoiceGroup("Applies To", listOf<Pair<String, String?>>("Any AirPods" to null) + pairs.map { (dev.podbridge.ui.Demo.name(it.name) ?: it.name) to it.address },
                a.pairAddress) { a = a.copy(pairAddress = it) }
        }

        Section(header = "Media Volume") {
            ToggleRow("Set Volume", a.volume != null, onCheckedChange = { on -> a = a.copy(volume = if (on) 50 else null) })
            a.volume?.let { v ->
                var local by remember(v) { mutableFloatStateOf(v / 100f) }
                PodSlider(local, { local = it }, { a = a.copy(volume = (local * 100).toInt()) }, "0%", "${(local * 100).toInt()}%")
            }
        }

        Spacer(Modifier.height(18.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            PillButton(if (a.hasActions) "Save" else "Choose at least one action", color = if (a.hasActions) p.accent else p.gray) {
                if (a.hasActions) save()
            }
        }
        if (id != null) Section {
            ListRow("Delete Automation", titleColor = p.red, onClick = {
                AutomationRunner.cancel(context, id); store.delete(id); onBack()
            })
        }
    }
}

@Composable
private fun <T> ChoiceGroup(header: String, options: List<Pair<String, T?>>, selected: T?, onSelect: (T?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.second == selected }?.first ?: "Don't change"
    Section(header = header) {
        ListRow(current, chevron = true, onClick = { expanded = !expanded })
        if (expanded) options.forEach { (label, value) ->
            Divider()
            CheckRow(label, value == selected) { onSelect(value); expanded = false }
        }
    }
}
