package dev.podbridge.service

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import dev.podbridge.protocol.EarState

/**
 * Things an iPhone does on the *phone* side that we have to replicate:
 *  - pause when a pod comes out, resume when it goes back in (ear detection), easing the volume
 *    back up so playback doesn't blast you the moment the AirPod is back in
 *  - lower the volume while you talk (Conversational Awareness)
 */
class MediaAssist(context: Context, private val log: (String) -> Unit = {}) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    var autoPauseEnabled = true
    private var lastInEar: Int? = null
    /** How many pods were in ear when we paused; we resume once that many are back. */
    private var pausedAtCount: Int? = null
    private var pausedAt = 0L
    /** The user's real volume, captured when we paused, to fade back up to. */
    private var volumeAtPause: Int? = null
    private var volumeBeforeDuck: Int? = null
    private var rampToken = 0

    /** Returns the number of pods in ear. */
    fun onEarDetection(primary: EarState, secondary: EarState): Int {
        val inEar = listOf(primary, secondary).count { it == EarState.IN_EAR }
        val previous = lastInEar
        lastInEar = inEar
        if (previous == null || previous == inEar) return inEar

        // Taking a pod out often fires a "you're speaking" event with no matching "stopped",
        // which would leave the volume ducked. Any ear change cancels Conversation Awareness ducking.
        if (inEar < previous) restoreVolume()

        if (!autoPauseEnabled) {
            log("Ear: $previous → $inEar (auto-pause off)")
            return inEar
        }

        val waitingToResume = pausedAtCount
        when {
            inEar < previous && audio.isMusicActive -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                if (waitingToResume == null) {
                    pausedAtCount = previous
                    pausedAt = SystemClock.elapsedRealtime()
                    volumeAtPause = audio.getStreamVolume(STREAM)
                }
                log("Ear: $previous → $inEar · paused")
            }
            waitingToResume != null && inEar >= waitingToResume -> {
                val fresh = SystemClock.elapsedRealtime() - pausedAt < RESUME_WINDOW_MS
                if (fresh && !audio.isMusicActive) resumeWithFadeIn()
                log("Ear: $previous → $inEar · ${if (fresh) "resumed" else "not resumed (too long)"}")
                pausedAtCount = null
                volumeAtPause = null
            }
            else -> log("Ear: $previous → $inEar · ${if (audio.isMusicActive) "playing" else "nothing playing"}")
        }
        return inEar
    }

    /** Resume at ~40% of the user's volume, then ease back up to it over ~2.5 s. */
    private fun resumeWithFadeIn() {
        val target = volumeAtPause ?: audio.getStreamVolume(STREAM)
        val start = (target * 0.4f).toInt().coerceAtLeast(1).coerceAtMost(target)
        setVolume(start)
        sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
        if (target <= start) return

        val token = ++rampToken
        val steps = target - start
        val stepDelay = (FADE_MILLIS / steps).coerceIn(60L, 400L)
        var current = start
        fun step() {
            if (token != rampToken) return
            // If the user changed the volume themselves, stop fading.
            if (audio.getStreamVolume(STREAM) != current) return
            current++
            setVolume(current)
            if (current < target) main.postDelayed({ step() }, stepDelay)
        }
        main.postDelayed({ step() }, 600) // let playback start first
    }

    fun onConversationActivity(level: Int) {
        // Only duck while both AirPods are in — otherwise it's noise from taking one out.
        if ((lastInEar ?: 0) < 2 || pausedAtCount != null) return
        val current = audio.getStreamVolume(STREAM)
        when (level) {
            1, 2 -> {
                rampToken++ // a fade-in in progress shouldn't fight the ducking
                val original = volumeBeforeDuck ?: current.also { volumeBeforeDuck = it }
                setVolume((original * 0.2f).toInt().coerceAtLeast(1))
            }
            3 -> volumeBeforeDuck?.let { setVolume((it * 0.5f).toInt().coerceAtLeast(1)) }
            in 6..9 -> restoreVolume()
        }
    }

    fun restoreVolume() {
        volumeBeforeDuck?.let { setVolume(it) }
        volumeBeforeDuck = null
    }

    private fun setVolume(v: Int) = audio.setStreamVolume(STREAM, v, 0)

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
        const val RESUME_WINDOW_MS = 10 * 60_000L
        const val FADE_MILLIS = 2500L
    }

    private fun sendMediaKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }
}
