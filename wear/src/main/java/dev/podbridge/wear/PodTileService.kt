package dev.podbridge.wear

import androidx.wear.protolayout.ActionBuilders
import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Button
import androidx.wear.protolayout.material.ButtonColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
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

/** "AirPods" tile: battery for each bud and the case, plus noise-mode icon buttons. */
class PodTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        // A tap on a mode button arrives here as the "last clickable".
        val clicked = requestParams.currentState.lastClickableId
        if (clicked.startsWith("mode:")) {
            val mode = clicked.removePrefix("mode:")
            PhoneLink.setModeLocally(this, mode)
            scope.launch { PhoneLink.send(this@PodTileService, "mode:$mode") }
        }
        val s = WatchStore.get(this)
        val layout = layout(this, s, requestParams.deviceConfiguration)
        return Futures.immediateFuture(
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RES_VERSION)
                .setFreshnessIntervalMillis(0)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        )
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(resources())

    internal companion object {
        /** Icons for the mode buttons. */
        internal fun resources(): ResourceBuilders.Resources =
            ResourceBuilders.Resources.Builder().setVersion(RES_VERSION).apply {
                MODES.forEach { m ->
                    addIdToImageMapping(
                        m.id,
                        ResourceBuilders.ImageResource.Builder()
                            .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(m.icon).build())
                            .build(),
                    )
                }
            }.build()

        internal fun layout(context: Context, s: PodsState, device: DeviceParameters): LayoutElementBuilders.LayoutElement {
            val small = device.screenWidthDp < 200
            val title = Text.Builder(context, s.shortName)
                .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                .setColor(argb(WHITE))
                .setMaxLines(1)
                .build()

            val content = LayoutElementBuilders.Column.Builder()
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)

            if (!s.connected) {
                content.addContent(
                    Text.Builder(context, if (s.time == 0L) "Open PodBridge on your phone" else "AirPods not connected")
                        .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                        .setColor(argb(GRAY))
                        .setMaxLines(2)
                        .build()
                )
            } else {
                // Battery: big number over a small label, for each bud and the case.
                val row = LayoutElementBuilders.Row.Builder()
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                listOf(Triple("L", s.left, s.leftCharging), Triple("Case", s.case, false), Triple("R", s.right, s.rightCharging))
                    .forEachIndexed { i, (label, v, charging) ->
                        if (i > 0) row.addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(if (small) 12f else 16f)).build())
                        row.addContent(
                            LayoutElementBuilders.Column.Builder()
                                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                                .addContent(
                                    Text.Builder(context, if (v < 0) "–" else "$v%")
                                        .setTypography(Typography.TYPOGRAPHY_TITLE3)
                                        .setColor(argb(batteryColor(v, charging).toArgb()))
                                        .build()
                                )
                                .addContent(
                                    // Charging shows as a green label (the tile can't draw the bolt inline).
                                    Text.Builder(context, label)
                                        .setTypography(Typography.TYPOGRAPHY_CAPTION3)
                                        .setColor(argb(if (charging) batteryColor(v, true).toArgb() else GRAY))
                                        .build()
                                )
                                .build()
                        )
                    }
                content.addContent(row.build())

                // Noise-mode buttons, only for the modes this model has.
                val modes = MODES.filter { s.modes?.contains(it.id) ?: true }
                if (modes.isNotEmpty()) {
                    content.addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(8f)).build())
                    val buttons = LayoutElementBuilders.Row.Builder()
                    val size = if (small) 36f else 44f
                    modes.forEachIndexed { i, m ->
                        if (i > 0) buttons.addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(if (small) 3f else 6f)).build())
                        val active = s.mode == m.id
                        buttons.addContent(
                            Button.Builder(context, clickable("mode:${m.id}"))
                                .setIconContent(m.id)
                                .setContentDescription(m.label)
                                .setSize(dp(size))
                                .setButtonColors(
                                    if (active) ButtonColors(argb(BLUE), argb(WHITE))
                                    else ButtonColors(argb(DARK), argb(GRAY))
                                )
                                .build()
                        )
                    }
                    content.addContent(buttons.build())
                    val current = MODES.firstOrNull { it.id == s.mode }
                    if (current != null) {
                        content.addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build())
                        content.addContent(
                            Text.Builder(context, current.label)
                                .setTypography(Typography.TYPOGRAPHY_CAPTION3)
                                .setColor(argb(BLUE))
                                .build()
                        )
                    }
                }
            }

            return PrimaryLayout.Builder(device)
                .setResponsiveContentInsetEnabled(true)
                .setPrimaryLabelTextContent(title)
                .setContent(content.build())
                .build()
        }

        private fun clickable(id: String) = ModifiersBuilders.Clickable.Builder()
            .setId(id)
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()

        private const val RES_VERSION = "2"
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val GRAY = 0xFF8E8E93.toInt()
        private const val BLUE = 0xFF0A84FF.toInt()
        private const val DARK = 0xFF2C2C2E.toInt()
    }
}
