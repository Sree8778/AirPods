package dev.podbridge.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.app.NotificationCompat
import dev.podbridge.PodBridgeApp
import dev.podbridge.R
import dev.podbridge.data.FindSettings
import dev.podbridge.data.LastSeen
import dev.podbridge.data.LastSeenStore
import dev.podbridge.data.SeenReason
import dev.podbridge.ui.MainActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Keeps the "last known location" up to date (like Find My does for AirPods connected to your iPhone)
 * and decides when to send a "left behind" alert.
 */
object LastSeenRecorder {

    /**
     * @param reason PUT_AWAY when both pods were in the case at disconnect (no alert),
     *               LEFT_BEHIND / DISCONNECTED otherwise (alert unless at a trusted place),
     *               WHILE_CONNECTED for periodic refreshes (no alert).
     */
    suspend fun record(context: Context, deviceName: String, reason: SeenReason) {
        val location = currentLocation(context)
        val address = location?.let { reverseGeocode(context, it) }
        LastSeenStore.get(context).add(
            LastSeen(
                timeMillis = System.currentTimeMillis(),
                deviceName = deviceName,
                latitude = location?.latitude,
                longitude = location?.longitude,
                accuracyMeters = location?.accuracy,
                address = address,
                reason = reason,
            )
        )
        if (reason == SeenReason.LEFT_BEHIND || reason == SeenReason.DISCONNECTED) maybeAlert(context, deviceName, location, address)
    }

    private fun maybeAlert(context: Context, deviceName: String, location: Location?, address: String?) {
        val cfg = FindSettings.get(context).value
        if (!cfg.notifyWhenLeftBehind) return
        if (location != null && cfg.trustedPlaces.any { it.contains(location.latitude, location.longitude) }) return

        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_FIND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val where = address?.let { "near $it" } ?: if (location != null) "at their last known location" else "(location unavailable)"
        val n = NotificationCompat.Builder(context, PodBridgeApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$deviceName left behind")
            .setContentText("Your AirPods were last seen $where.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Your AirPods were last seen $where. Tap to see them on the map."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
        } catch (_: SecurityException) {}
    }

    suspend fun currentLocation(context: Context): Location? {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = if (lm.hasProvider(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER else LocationManager.GPS_PROVIDER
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

    /** "1 Infinite Loop, Cupertino" style short address, or null if offline / unavailable. */
    suspend fun reverseGeocode(context: Context, loc: Location): String? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(6_000) {
            suspendCancellableCoroutine { cont ->
                try {
                    Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                val a = addresses.firstOrNull()
                                val street = listOfNotNull(a?.subThoroughfare, a?.thoroughfare).joinToString(" ").ifBlank { null }
                                val line = listOfNotNull(street ?: a?.featureName, a?.locality).joinToString(", ").ifBlank { null }
                                if (cont.isActive) cont.resume(line)
                            }
                            override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                        })
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private const val NOTIF_ID = 2
}
