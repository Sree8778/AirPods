package dev.podbridge.wear

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

/** Watch-face complication: AirPods battery (lowest earbud) as a ring or short text. */
class PodComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, 80, "80%")

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val s = WatchStore.get(this)
        val level = s.budLevel
        val text = when {
            level < 0 -> "--"
            else -> "$level%"
        }
        return build(request.complicationType, level.coerceAtLeast(0), text)
    }

    private fun build(type: ComplicationType, level: Int, text: String): ComplicationData? {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, WatchActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val description = PlainComplicationText.Builder("AirPods battery $text").build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(level.toFloat(), 0f, 100f, description)
                .setText(PlainComplicationText.Builder(text).build())
                .setTitle(PlainComplicationText.Builder("Pods").build())
                .setTapAction(tap)
                .build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder(text).build(), description)
                .setTitle(PlainComplicationText.Builder("Pods").build())
                .setTapAction(tap)
                .build()
            else -> null
        }
    }
}
