package dev.podbridge.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

/** Watch-face complication: AirPods battery (lowest earbud) as a ring, short or long text, or an icon. */
class PodComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        build(type, PodsState(connected = true, left = 80, right = 75, case = 60, time = 1))

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        build(request.complicationType, WatchStore.get(this))

    private fun build(type: ComplicationType, s: PodsState): ComplicationData? {
        val level = s.budLevel
        val text = if (level < 0) "--" else "$level%"
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, WatchActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_earbuds)).build()
        val description = PlainComplicationText.Builder("AirPods battery $text").build()
        fun plain(t: String) = PlainComplicationText.Builder(t).build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(level.coerceAtLeast(0).toFloat(), 0f, 100f, description)
                .setText(plain(text))
                .setMonochromaticImage(icon)
                .setTapAction(tap)
                .build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(plain(text), description)
                .setMonochromaticImage(icon)
                .setTapAction(tap)
                .build()
            ComplicationType.LONG_TEXT -> {
                fun p(v: Int) = if (v < 0) "–" else "$v%"
                val long = if (!s.connected) "AirPods not connected"
                else "L ${p(s.left)}  R ${p(s.right)}  Case ${p(s.case)}"
                LongTextComplicationData.Builder(plain(long), description)
                    .setTitle(plain(s.shortName))
                    .setMonochromaticImage(icon)
                    .setTapAction(tap)
                    .build()
            }
            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(icon, description)
                .setTapAction(tap)
                .build()
            else -> null
        }
    }
}
