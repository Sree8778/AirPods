package dev.podbridge.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.app.NotificationCompat
import dev.podbridge.PodBridgeApp
import dev.podbridge.R
import dev.podbridge.data.LastSeen
import dev.podbridge.data.LastSeenStore
import dev.podbridge.ui.MainActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.resume

/** Records where the AirPods were when they disconnected, then posts a "left behind?" alert. */
object LastSeenRecorder {

    suspend fun record(context: Context, deviceName: String) {
        val location = currentLocation(context)
        LastSeenStore.get(context).add(
            LastSeen(
                timeMillis = System.currentTimeMillis(),
                deviceName = deviceName,
                latitude = location?.latitude,
                longitude = location?.longitude,
                accuracyMeters = location?.accuracy,
            )
        )
        postAlert(context, deviceName, location != null)
    }

    private suspend fun currentLocation(context: Context): Location? {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = when {
            lm.hasProvider(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            else -> LocationManager.GPS_PROVIDER
        }
        return try {
            withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc -> cont.resume(loc) }
                }
            } ?: lm.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        }
    }

    private fun postAlert(context: Context, deviceName: String, hasLocation: Boolean) {
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_FIND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        val text = if (hasLocation) "Disconnected at $time. Tap to see where." else "Disconnected at $time (no location permission)."
        val n = NotificationCompat.Builder(context, PodBridgeApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("$deviceName disconnected")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
        } catch (_: SecurityException) {}
    }

    private const val NOTIF_ID = 2
}
