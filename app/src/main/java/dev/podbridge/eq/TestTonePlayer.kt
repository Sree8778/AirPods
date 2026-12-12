package dev.podbridge.eq

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Plays calibrated test tones for the listening test: three short beeps in one ear at a given
 * level (dBFS). The system media volume is pinned to a fixed step during the test so results are
 * comparable, and restored afterwards.
 */
class TestTonePlayer(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var savedVolume: Int? = null

    fun begin() {
        savedVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * 0.6f).toInt(), 0)
        EqEngine.setSuspended(true)
    }

    fun end() {
        savedVolume?.let { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
        savedVolume = null
        EqEngine.setSuspended(false)
    }

    /** Blocks for ~1.4 s while three beeps play. */
    suspend fun beeps(freq: Int, dbfs: Float, leftEar: Boolean) = withContext(Dispatchers.Default) {
        val rate = 44_100
        val beep = (rate * 0.25).toInt()
        val gap = (rate * 0.2).toInt()
        val frames = 3 * beep + 2 * gap
        val amp = 10.0.pow(dbfs / 20.0)
        val ramp = (rate * 0.02).toInt()
        val pcm = ShortArray(frames * 2)
        var f = 0
        repeat(3) { b ->
            for (i in 0 until beep) {
                val env = min(1.0, min(i, beep - i).toDouble() / ramp)
                val s = (sin(2 * PI * freq * i / rate) * amp * env * Short.MAX_VALUE).toInt().toShort()
                pcm[2 * f] = if (leftEar) s else 0
                pcm[2 * f + 1] = if (leftEar) 0 else s
                f++
            }
            if (b < 2) f += gap
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((frames * 1000L / rate) + 120)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
