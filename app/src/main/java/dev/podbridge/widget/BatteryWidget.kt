package dev.podbridge.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.podbridge.data.Battery
import dev.podbridge.ui.MainActivity

/** What the widget shows; persisted so it survives the app process being killed. */
data class WidgetSnapshot(
    val name: String, val connected: Boolean,
    val left: Battery, val right: Battery, val case: Battery,
) {
    companion object {
        private const val PREFS = "widget"

        fun load(context: Context): WidgetSnapshot {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            fun b(k: String) = Battery(sp.getInt(k, -1).takeIf { it >= 0 }, sp.getBoolean("${k}c", false))
            return WidgetSnapshot(sp.getString("name", null) ?: "AirPods", sp.getBoolean("connected", false), b("l"), b("r"), b("c"))
        }

        suspend fun save(context: Context, s: WidgetSnapshot) {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            fun put(k: String, b: Battery) {
                if (b.level != null) sp.putInt(k, b.level) else sp.remove(k)
                sp.putBoolean("${k}c", b.charging)
            }
            sp.putString("name", s.name).putBoolean("connected", s.connected)
            put("l", s.left); put("r", s.right); put("c", s.case)
            sp.apply()
            BatteryWidget().updateAll(context)
        }

        /** Keep the last battery levels but mark as disconnected. */
        suspend fun markDisconnected(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("connected", false).apply()
            BatteryWidget().updateAll(context)
        }
    }
}

class BatteryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent { WidgetBody(snap) }
    }
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = BatteryWidget()
}

private val bg = ColorProvider(day = Color.White, night = Color(0xFF1C1C1E))
private val label = ColorProvider(day = Color.Black, night = Color.White)
private val secondary = ColorProvider(day = Color(0x993C3C43), night = Color(0x99EBEBF5))
private val track = ColorProvider(day = Color(0x33787880), night = Color(0x5C787880))
private val green = ColorProvider(day = Color(0xFF34C759), night = Color(0xFF30D158))
private val red = ColorProvider(day = Color(0xFFFF3B30), night = Color(0xFFFF453A))

@Composable
private fun WidgetBody(s: WidgetSnapshot) {
    Column(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(22.dp).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Text(
            s.name, maxLines = 1,
            style = TextStyle(color = label, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        Text(
            if (s.connected) "Connected" else "Last known",
            style = TextStyle(color = secondary, fontSize = 11.sp),
        )
        Spacer(GlanceModifier.defaultWeight())
        Item("Left", s.left)
        Spacer(GlanceModifier.height(6.dp))
        Item("Right", s.right)
        Spacer(GlanceModifier.height(6.dp))
        Item("Case", s.case)
    }
}

@Composable
private fun Item(name: String, b: Battery) {
    Column(GlanceModifier.fillMaxWidth()) {
        Row(GlanceModifier.fillMaxWidth()) {
            Text(name, style = TextStyle(color = secondary, fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
            Text(
                (b.level?.let { "$it%" } ?: "—") + if (b.charging) " ⚡" else "",
                style = TextStyle(color = label, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            )
        }
        LinearProgressIndicator(
            progress = (b.level ?: 0) / 100f,
            modifier = GlanceModifier.fillMaxWidth().height(5.dp).cornerRadius(3.dp),
            color = if ((b.level ?: 100) <= 20 && !b.charging) red else green,
            backgroundColor = track,
        )
    }
}
