package dev.podbridge.service

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import dev.podbridge.protocol.EarState

/**
 * Things an iPhone does on the *phone* side that we have to replicate:
 *  - pause when a pod comes out, resume when it goes back in (ear detection)
 *  - lower the volume while you talk (Conversational Awareness)
 */
class MediaAssist(context: Context, private val log: (String) -> Unit = {}) {
    private val audio = context.getSystemService(AudioManager::class.java)

    var autoPauseEnabled = true
    private var lastInEar: Int? = null
    /** How many pods were in ear when we paused; we resume once that many are back. */
    private var pausedAtCount: Int? = null
    private var pausedAt = 0L
    private var volumeBeforeDuck: Int? = null

    /** Returns the number of pods in ear. */
    fun onEarDetection(primary: EarState, secondary: EarState): Int {
        val inEar = listOf(primary, secondary).count { it == EarState.IN_EAR }
        val previous = lastInEar
        lastInEar = inEar
        if (previous == null || previous == inEar) return inEar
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
                }
                log("Ear: $previous → $inEar · paused")
            }
            waitingToResume != null && inEar >= waitingToResume -> {
                val fresh = SystemClock.elapsedRealtime() - pausedAt < RESUME_WINDOW_MS
                if (fresh && !audio.isMusicActive) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                log("Ear: $previous → $inEar · ${if (fresh) "resumed" else "not resumed (too long)"}")
                pausedAtCount = null
            }
            else -> log("Ear: $previous → $inEar · ${if (audio.isMusicActive) "playing" else "nothing playing"}")
        }
        return inEar
    }

    fun onConversationActivity(level: Int) {
        val stream = AudioManager.STREAM_MUSIC
        val current = audio.getStreamVolume(stream)
        when (level) {
            1, 2 -> {
                val original = volumeBeforeDuck ?: current.also { volumeBeforeDuck = it }
                setVolume((original * 0.2f).toInt().coerceAtLeast(1))
            }
            3 -> volumeBeforeDuck?.let { setVolume((it * 0.5f).toInt().coerceAtLeast(1)) }
            in 6..9 -> volumeBeforeDuck?.let { setVolume(it); volumeBeforeDuck = null }
        }
    }

    fun restoreVolume() {
        volumeBeforeDuck?.let { setVolume(it) }
        volumeBeforeDuck = null
    }

    private fun setVolume(v: Int) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)

    private companion object { const val RESUME_WINDOW_MS = 10 * 60_000L }

    private fun sendMediaKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }
}
