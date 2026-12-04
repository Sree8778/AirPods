package dev.podbridge.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * "Play Sound" for connected AirPods: a loud, rising chirp pattern played through the AirPods at full
 * volume (like Find My). Each side can be muted live so you can find one AirPod at a time.
 * Stops on its own after two minutes.
 */
object FindSound {
    private const val RATE = 44_100
    private const val MAX_MILLIS = 120_000L

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing
    val muteLeft = MutableStateFlow(false)
    val muteRight = MutableStateFlow(false)

    @Volatile private var stopRequested = false
    private var worker: Thread? = null

    /** One cycle: three quick rising chirps, then a pause. Mono samples in [-1, 1]. */
    private val pattern: FloatArray by lazy {
        val out = ArrayList<Float>()
        repeat(3) {
            val n = (RATE * 0.16).toInt()
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / n
                val f = 1800 + 2600 * t                       // 1.8 → 4.4 kHz sweep
                phase += 2 * PI * f / RATE
                val env = minOf(1.0, t * 20) * minOf(1.0, (1 - t) * 12) // soft attack / release
                out += (sin(phase) * env * 0.95).toFloat()
            }
            repeat((RATE * 0.06).toInt()) { out += 0f }
        }
        repeat((RATE * 0.55).toInt()) { out += 0f }
        out.toFloatArray()
    }

    fun play(context: Context) {
        if (_playing.value) return
        val audio = context.getSystemService(AudioManager::class.java)
        stopRequested = false
        _playing.value = true

        worker = thread(name = "FindSound") {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build()
            audio.requestAudioFocus(focus)
            val savedVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)

            val chunk = 2048
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
                )
                .setBufferSizeInBytes(chunk * 4 * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            try {
                track.play()
                val started = System.currentTimeMillis()
                val buf = ShortArray(chunk * 2)
                var pos = 0
                while (!stopRequested && System.currentTimeMillis() - started < MAX_MILLIS) {
                    val l = if (muteLeft.value) 0f else 1f
                    val r = if (muteRight.value) 0f else 1f
                    for (i in 0 until chunk) {
                        val s = pattern[pos] * Short.MAX_VALUE
                        buf[2 * i] = (s * l).toInt().toShort()
                        buf[2 * i + 1] = (s * r).toInt().toShort()
                        pos = (pos + 1) % pattern.size
                    }
                    track.write(buf, 0, buf.size)
                }
            } finally {
                runCatching { track.stop() }
                track.release()
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, savedVolume, 0)
                audio.abandonAudioFocusRequest(focus)
                _playing.value = false
            }
        }
    }

    fun stop() {
        stopRequested = true
    }
}
