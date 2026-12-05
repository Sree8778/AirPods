package dev.podbridge.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import dev.podbridge.data.AppPrefs
import dev.podbridge.data.PodRepository
import dev.podbridge.protocol.HeadGestureDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** While a call is ringing: turn on head tracking, nod = answer, shake = decline. */
class CallGestureController(private val context: Context, private val scope: CoroutineScope) {
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val telecom = context.getSystemService(TelecomManager::class.java)
    private var ringing = false
    private var job: Job? = null
    private var registered = false

    private val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) = onState(state)
    }

    fun start() {
        if (!hasPermissions() || registered) return
        try {
            telephony.registerTelephonyCallback(context.mainExecutor, callback)
            registered = true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot listen for calls", e)
        }
    }

    fun stop() {
        if (registered) telephony.unregisterTelephonyCallback(callback)
        registered = false
        endRinging()
    }

    /** Called when a call starts ringing (used for automatic device switching). */
    var onRinging: (() -> Unit)? = null

    private fun onState(state: Int) {
        if (state == TelephonyManager.CALL_STATE_RINGING) onRinging?.invoke()
        val enabled = AppPrefs.get(context).value.headGestures
        if (state == TelephonyManager.CALL_STATE_RINGING && enabled && PodRepository.state.value.controlChannelConnected) {
            if (ringing) return
            ringing = true
            PodRepository.acquireHeadTracking()
            PodRepository.log("Call ringing: listening for head gestures")
            job = scope.launch {
                val g = PodRepository.gestures.first()
                act(g)
                endRinging()
            }
        } else if (state != TelephonyManager.CALL_STATE_RINGING) {
            endRinging()
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun act(g: HeadGestureDetector.Gesture) {
        try {
            when (g) {
                HeadGestureDetector.Gesture.NOD -> telecom.acceptRingingCall()
                HeadGestureDetector.Gesture.SHAKE -> telecom.endCall()
            }
            PodRepository.log("Head gesture $g → ${if (g == HeadGestureDetector.Gesture.NOD) "answered" else "declined"}")
        } catch (e: Exception) {
            Log.w(TAG, "Could not act on call", e)
        }
    }

    private fun endRinging() {
        job?.cancel()
        job = null
        if (ringing) PodRepository.releaseHeadTracking()
        ringing = false
    }

    private fun hasPermissions() = listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)
        .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    companion object { private const val TAG = "CallGestures" }
}
