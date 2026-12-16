package dev.podbridge.wear

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.tiles.renderer.TileRenderer

/** Debug only: renders the AirPods tile full screen, using the current saved state and screen size. */
class TilePreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        val cfg = resources.configuration
        val device = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(cfg.screenWidthDp)
            .setScreenHeightDp(cfg.screenWidthDp)
            .setScreenDensity(resources.displayMetrics.density)
            .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
            .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
            .build()
        val layout = LayoutElementBuilders.Layout.fromLayoutElement(
            PodTileService.layout(this, WatchStore.get(this), device),
        )
        TileRenderer(this, ContextCompat.getMainExecutor(this)) { }
            .inflateAsync(layout, PodTileService.resources(), root)
    }
}
