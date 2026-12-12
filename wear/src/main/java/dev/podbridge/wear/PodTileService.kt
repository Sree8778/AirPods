package dev.podbridge.wear

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Button
import androidx.wear.protolayout.material.ButtonColors
import androidx.wear.protolayout.material.Colors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.MultiButtonLayout
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** "AirPods" tile: battery for each bud and the case, plus noise-mode buttons. */
class PodTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val modes = listOf(
        "off" to "Off",
        "transparency" to "Trans",
        "adaptive" to "Adapt",
        "anc" to "ANC",
    )

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        // A tap on a mode button arrives here as the "last clickable".
        val clicked = requestParams.currentState.lastClickableId
        if (clicked.startsWith("mode:")) {
            val mode = clicked.removePrefix("mode:")
            PhoneLink.setModeLocally(this, mode)
            scope.launch { PhoneLink.send(this@PodTileService, "mode:$mode") }
        }
        val s = WatchStore.get(this)
        val layout = layout(s, requestParams.deviceConfiguration)
        return Futures.immediateFuture(
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RES_VERSION)
                .setFreshnessIntervalMillis(0)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        )
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion(RES_VERSION).build())

    private fun layout(s: PodsState, device: DeviceParameters): LayoutElementBuilders.LayoutElement {
        val title = Text.Builder(this, s.name.take(22))
            .setTypography(Typography.TYPOGRAPHY_CAPTION1)
            .setColor(argb(0xFFFFFFFF.toInt()))
            .build()

        val battery = if (!s.connected && s.time == 0L) "Open PodBridge on your phone" else listOf(
            "L " + pct(s.left, s.leftCharging),
            "R " + pct(s.right, s.rightCharging),
            "Case " + pct(s.case, false),
        ).joinToString("  ")
        val status = Text.Builder(this, if (s.connected) battery else "Not connected")
            .setTypography(Typography.TYPOGRAPHY_CAPTION2)
            .setColor(argb(if (s.connected) 0xFFB3B3B3.toInt() else 0xFF8E8E93.toInt()))
            .setMaxLines(2)
            .build()

        val buttons = MultiButtonLayout.Builder()
        modes.forEach { (id, label) ->
            val active = s.mode == id && s.connected
            buttons.addButtonContent(
                Button.Builder(this, clickable("mode:$id"))
                    .setTextContent(label)
                    .setButtonColors(
                        if (active) ButtonColors(argb(0xFF0A84FF.toInt()), argb(0xFFFFFFFF.toInt()))
                        else ButtonColors(argb(0xFF2C2C2E.toInt()), argb(0xFFFFFFFF.toInt()))
                    )
                    .build()
            )
        }

        return PrimaryLayout.Builder(device)
            .setPrimaryLabelTextContent(title)
            .setContent(
                LayoutElementBuilders.Column.Builder()
                    .addContent(status)
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(androidx.wear.protolayout.DimensionBuilders.dp(6f)).build())
                    .addContent(buttons.build())
                    .build()
            )
            .build()
    }

    private fun clickable(id: String) = ModifiersBuilders.Clickable.Builder()
        .setId(id)
        .setOnClick(ActionBuilders.LoadAction.Builder().build())
        .build()

    private fun pct(v: Int, charging: Boolean) = if (v < 0) "–" else "$v%" + if (charging) "⚡" else ""

    companion object {
        private const val RES_VERSION = "1"
        @Suppress("unused") private val COLORS = Colors.DEFAULT
    }
}
