package dev.podbridge.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/** PodBridge's public pages: privacy policy, source code and licences. */
object Links {
    private const val REPO = "https://github.com/Sree8778/AirPods"
    const val PRIVACY = "$REPO/blob/main/docs/PRIVACY.md"
    const val SOURCE = REPO
    const val LICENSES = "$REPO/blob/main/THIRD_PARTY_NOTICES.md"

    /** Opens [url] in a browser tab inside the app, or any browser if Custom Tabs aren't available. */
    fun open(context: Context, url: String) {
        val uri = Uri.parse(url)
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setColorScheme(CustomTabsIntent.COLOR_SCHEME_SYSTEM)
                .build()
                .launchUrl(context, uri)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }
}
