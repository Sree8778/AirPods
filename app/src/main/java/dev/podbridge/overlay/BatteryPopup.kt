package dev.podbridge.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.podbridge.data.PodRepository
import dev.podbridge.ui.components.*
import dev.podbridge.ui.theme.LocalPalette
import dev.podbridge.ui.theme.PodTheme
import dev.podbridge.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * The "case opened" card: slides up from the bottom over whatever is on screen, shows battery for
 * both pods and the case, and dismisses itself. Uses a system overlay window, so it needs the
 * "Display over other apps" permission.
 */
object BatteryPopup {
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var lastShown = 0L

    fun canShow(context: Context) = Settings.canDrawOverlays(context)

    fun show(context: Context) {
        val now = System.currentTimeMillis()
        // Cooldown also covers quick disconnect/reconnect blips.
        if (view != null || now - lastShown < 2 * 60_000 || !canShow(context)) return
        lastShown = now

        val wm = context.getSystemService(WindowManager::class.java)
        val lifecycleOwner = OverlayOwner().also { it.start() }
        val compose = ComposeView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        }
        compose.setContent { PodTheme { PopupContent(onGone = { dismiss(context) }) } }
        compose.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_OUTSIDE) { dismiss(context); true } else false
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            dimAmount = 0.25f
            windowAnimations = android.R.style.Animation_InputMethod
        }
        try {
            wm.addView(compose, params)
            view = compose
            owner = lifecycleOwner
        } catch (_: Exception) {
            lifecycleOwner.stop()
        }
    }

    fun dismiss(context: Context) {
        val v = view ?: return
        view = null
        try { context.getSystemService(WindowManager::class.java).removeView(v) } catch (_: Exception) {}
        owner?.stop()
        owner = null
    }
}

@Composable
private fun PopupContent(onGone: () -> Unit) {
    val p = LocalPalette.current
    val s by PodRepository.state.collectAsState()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
        delay(7000)
        visible = false
        delay(400)
        onGone()
    }
    // Centred card at phone width on landscape, foldable and tablet screens.
    Box(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(10.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.widthIn(max = 480.dp),
            enter = slideInVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)) { it },
            exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(300)),
        ) {
            Column(
                Modifier.fillMaxWidth().shadow(24.dp, RoundedCornerShape(38.dp)).clip(RoundedCornerShape(38.dp))
                    .background(p.card).padding(top = 22.dp, bottom = 18.dp, start = 18.dp, end = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(dev.podbridge.ui.Demo.name(s.deviceName) ?: "AirPods", style = Type.title3, color = p.label, maxLines = 1)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    BatteryRing("Left", s.left.level, s.left.charging, size = 76.dp) {
                        BudGlyph(Modifier.size(38.dp), left = true, dim = s.left.level == null)
                    }
                    BatteryRing("Case", s.case.level, s.case.charging, size = 76.dp) {
                        CaseGlyph(Modifier.size(44.dp), dim = s.case.level == null, charging = s.case.charging)
                    }
                    BatteryRing("Right", s.right.level, s.right.charging, size = 76.dp) {
                        BudGlyph(Modifier.size(38.dp), left = false, dim = s.right.level == null)
                    }
                }
                Spacer(Modifier.height(18.dp))
                PillButton("Done", onClick = { visible = false; onGone() })
            }
        }
    }
}

/** Minimal lifecycle + saved-state owner so Compose can run inside a WindowManager view. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun start() {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
