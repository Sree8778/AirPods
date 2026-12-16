package dev.podbridge

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class PodBridgeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        dev.podbridge.data.Profiles.init(this)
        dev.podbridge.ui.Demo.init(this)
        dev.podbridge.eq.EqEngine.init(this)
        // osmdroid: identify ourselves to the OpenStreetMap tile servers and cache tiles in app storage.
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = java.io.File(cacheDir, "osmdroid")
            osmdroidTileCache = java.io.File(cacheDir, "osmdroid/tiles")
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "AirPods status", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Left-behind alerts", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SWITCH, "Device switching", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    companion object {
        const val CHANNEL_STATUS = "status"
        const val CHANNEL_ALERTS = "alerts"
        const val CHANNEL_SWITCH = "switch"
    }
}
