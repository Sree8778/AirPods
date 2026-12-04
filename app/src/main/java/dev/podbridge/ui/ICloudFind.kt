package dev.podbridge.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens Apple's own Find My website. The user signs in on Apple's page, inside a browser tab,
 * so PodBridge never sees the Apple Account password or 2FA codes.
 */
object ICloudFind {
    private val URL: Uri = Uri.parse("https://www.icloud.com/find")

    fun open(context: Context) {
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setColorScheme(CustomTabsIntent.COLOR_SCHEME_SYSTEM)
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
                .launchUrl(context, URL)
        } catch (_: Exception) {
            // No Custom Tabs browser: fall back to any browser.
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, URL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }
}
