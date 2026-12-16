package dev.podbridge.ui

import android.Manifest
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.podbridge.bt.AirPodsDetector
import dev.podbridge.bt.AudioConnector
import dev.podbridge.data.SwitchSettings
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import dev.podbridge.data.PodRepository
import dev.podbridge.service.PodService
import dev.podbridge.ui.screens.AccessibilityScreen
import dev.podbridge.ui.screens.DebugScreen
import dev.podbridge.ui.screens.FindScreen
import dev.podbridge.ui.screens.FindNearbyScreen
import dev.podbridge.ui.screens.EqualizerScreen
import dev.podbridge.ui.screens.AutomationsScreen
import dev.podbridge.ui.screens.BatteryHealthScreen
import dev.podbridge.ui.screens.MyAirPodsScreen
import dev.podbridge.ui.screens.AutomationEditScreen
import dev.podbridge.ui.screens.HearingTestScreen
import dev.podbridge.ui.screens.HeadGesturesScreen
import dev.podbridge.ui.screens.HomeScreen
import dev.podbridge.ui.screens.OnboardingScreen
import dev.podbridge.ui.screens.PressHoldScreen
import dev.podbridge.ui.theme.PodTheme
import java.util.regex.Pattern

enum class Route { HOME, PRESS_HOLD, ACCESSIBILITY, HEAD_GESTURES, FIND, FIND_NEARBY, EQUALIZER, HEARING_TEST, AUTOMATIONS, AUTOMATION_EDIT, BATTERY_HEALTH, HEART_RATE, MY_AIRPODS, DEBUG }

/** Things screens need the Activity for (permissions, system settings, companion pairing). */
data class AppActions(
    val hasOverlayPermission: () -> Boolean,
    val requestOverlayPermission: () -> Unit,
    val hasPhonePermissions: () -> Boolean,
    val requestPhonePermissions: (onResult: (Boolean) -> Unit) -> Unit,
    val companionActive: Boolean,
    val setupCompanion: () -> Unit,
    val openAppSettings: () -> Unit,
    val useOnThisPhone: () -> Unit,
)

private const val KEY_STACK = "nav_stack"
private const val KEY_EDITING = "editing_automation"

class MainActivity : ComponentActivity() {
    private var stack by mutableStateOf(listOf(Route.HOME))
    private var editingAutomation: String? by mutableStateOf(null)
    private var permissionsGranted by mutableStateOf(false)
    private var companionActive by mutableStateOf(false)
    private var resumeTick by mutableStateOf(0)
    private var phoneCallback: ((Boolean) -> Unit)? = null

    private val corePermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    private val phonePermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            phoneCallback?.invoke(result.values.all { it })
            phoneCallback = null
        }

    private val companionChooser =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let { b ->
            b.getStringArrayList(KEY_STACK)?.mapNotNull { n -> Route.entries.firstOrNull { it.name == n } }
                ?.takeIf { it.isNotEmpty() }?.let { stack = it }
            editingAutomation = b.getString(KEY_EDITING)
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)  // not again after rotate/fold
        refresh()

        setContent {
            PodTheme {
                @Suppress("UNUSED_VARIABLE") val tick = resumeTick // re-read permission state on resume
                if (!permissionsGranted) {
                    dev.podbridge.ui.components.AdaptiveFrame(dev.podbridge.ui.theme.LocalPalette.current.background) {
                        OnboardingScreen(onContinue = { corePermissions.launch(CORE_PERMISSIONS) })
                    }
                    return@PodTheme
                }
                val actions = AppActions(
                    hasOverlayPermission = { Settings.canDrawOverlays(this) },
                    requestOverlayPermission = {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    },
                    hasPhonePermissions = { PHONE_PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } },
                    requestPhonePermissions = { cb -> phoneCallback = cb; phonePermissions.launch(PHONE_PERMISSIONS) },
                    companionActive = companionActive,
                    setupCompanion = ::setupCompanion,
                    openAppSettings = {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    },
                    useOnThisPhone = ::useOnThisPhone,
                )
                val back = { stack = stack.dropLast(1) }
                BackHandler(enabled = stack.size > 1) { back() }

                AnimatedContent(
                    targetState = stack,
                    transitionSpec = {
                        val push = targetState.size >= initialState.size
                        if (push) {
                            slideInHorizontally(tween(320)) { it } togetherWith
                                (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(320), 0.6f))
                        } else {
                            (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(320), 0.6f)) togetherWith
                                slideOutHorizontally(tween(320)) { it }
                        }
                    },
                    label = "nav",
                ) { s ->
                    dev.podbridge.ui.components.AdaptiveFrame(
                        dev.podbridge.ui.theme.LocalPalette.current.background,
                        fullBleed = s.last() == Route.FIND_NEARBY,
                    ) {
                    when (s.last()) {
                        Route.HOME -> HomeScreen(actions) { stack = stack + it }
                        Route.PRESS_HOLD -> PressHoldScreen(back)
                        Route.ACCESSIBILITY -> AccessibilityScreen(back)
                        Route.HEAD_GESTURES -> HeadGesturesScreen(back)
                        Route.FIND -> FindScreen(back, actions.openAppSettings) { stack = stack + Route.FIND_NEARBY }
                        Route.FIND_NEARBY -> FindNearbyScreen(back)
                        Route.EQUALIZER -> EqualizerScreen(back) { stack = stack + Route.HEARING_TEST }
                        Route.HEARING_TEST -> HearingTestScreen(back) { stack = stack.dropLast(1) }
                        Route.AUTOMATIONS -> AutomationsScreen(back) { id -> editingAutomation = id; stack = stack + Route.AUTOMATION_EDIT }
                        Route.AUTOMATION_EDIT -> AutomationEditScreen(editingAutomation, back)
                        Route.BATTERY_HEALTH -> BatteryHealthScreen(back)
                        Route.HEART_RATE -> dev.podbridge.ui.screens.HeartRateScreen(back)
                        Route.MY_AIRPODS -> MyAirPodsScreen(back)
                        Route.DEBUG -> DebugScreen(back)
                    }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_STACK, ArrayList(stack.map { it.name }))
        outState.putString(KEY_EDITING, editingAutomation)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /**
     * Bring the AirPods to this phone: claim them over the control channel (if it's open), then ask
     * Android to connect audio. If Android refuses (non-system apps can't always), open Bluetooth
     * settings so it's one tap; the takeover completes automatically once they connect.
     */
    private fun useOnThisPhone() {
        getSystemService(android.app.NotificationManager::class.java).cancel(3)
        lifecycleScope.launch {
            if (!dev.podbridge.service.Switcher.useOnThisPhone(this@MainActivity)) {
                Toast.makeText(this@MainActivity, "Tap your AirPods to connect them to this phone", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        }
    }

    /** Notification taps and app-icon shortcuts. */
    private fun handleIntent(intent: Intent) {
        when {
            intent.action == ACTION_TAKE_OVER -> { stack = listOf(Route.HOME); useOnThisPhone() }
            intent.action == ACTION_OPEN_ICLOUD_FIND -> {
                stack = listOf(Route.HOME, Route.FIND)
                ICloudFind.open(this)
            }
            intent.action == ACTION_OPEN_NEARBY -> stack = listOf(Route.HOME, Route.FIND, Route.FIND_NEARBY)
            intent.action == ACTION_OPEN_FIND -> stack = listOf(Route.HOME, Route.FIND)
            intent.getIntExtra(EXTRA_TAB, 0) == TAB_FIND -> stack = listOf(Route.HOME, Route.FIND)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        resumeTick++
    }

    private fun refresh() {
        permissionsGranted = CORE_PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        companionActive = try {
            getSystemService(CompanionDeviceManager::class.java).myAssociations.isNotEmpty()
        } catch (_: Exception) { false }
        val st = PodRepository.state.value
        if (permissionsGranted && !st.bluetoothConnected) {
            AirPodsDetector.connectedAirPods(this)?.let { PodService.start(this, it.address) }
        } else if (permissionsGranted && !st.controlChannelConnected && PodRepository.connection?.isRunning != true) {
            // Connected, but the controls are locked because the control channel gave up: try again.
            AirPodsDetector.connectedAirPods(this)?.let {
                PodRepository.log("Controls unavailable; reopening the control channel")
                PodService.start(this, it.address)
            }
        }
    }

    /** Companion pairing: lets Android wake PodBridge whenever the AirPods connect, even in the background. */
    private fun setupCompanion() {
        val cdm = getSystemService(CompanionDeviceManager::class.java)
        val address = PodRepository.state.value.deviceAddress
        val filter = BluetoothDeviceFilter.Builder().apply {
            if (address != null) setAddress(address) else setNamePattern(Pattern.compile(".*AirPods.*"))
        }.build()
        val request = AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(address != null).build()
        cdm.associate(request, mainExecutor, object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                companionChooser.launch(IntentSenderRequest.Builder(intentSender).build())
            }

            override fun onAssociationCreated(info: AssociationInfo) {
                try {
                    cdm.startObservingDevicePresence(ObservingDevicePresenceRequest.Builder().setAssociationId(info.id).build())
                } catch (e: Exception) {
                    Log.w("MainActivity", "Could not observe presence", e)
                }
                companionActive = true
                Toast.makeText(this@MainActivity, "Automatic Start is on", Toast.LENGTH_SHORT).show()
            }

            override fun onFailure(error: CharSequence?) {
                Log.w("MainActivity", "Association failed: $error")
            }
        })
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_FIND = 1
        const val ACTION_OPEN_ICLOUD_FIND = "dev.podbridge.OPEN_ICLOUD_FIND"
        const val ACTION_OPEN_FIND = "dev.podbridge.OPEN_FIND"
        const val ACTION_OPEN_NEARBY = "dev.podbridge.OPEN_NEARBY"
        const val ACTION_TAKE_OVER = "dev.podbridge.TAKE_OVER"

        val CORE_PERMISSIONS = arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        val PHONE_PERMISSIONS = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
        )
    }
}
