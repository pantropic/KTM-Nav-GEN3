package com.navigator.app.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.navigator.app.audio.CallAudioRouter
import com.navigator.app.logging.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CallController(private val context: Context, private val scope: CoroutineScope) {

    private companion object {
        val ROUTE_ATTEMPTS_MS = listOf(2000L, 3000L, 4000L)
    }

    private val router = CallAudioRouter(context)
    private var routeJob: Job? = null
    private var started = false

    var isRinging = false
        private set

    private val monitor = CallStateMonitor(
        context,
        onRingingChanged = { isRinging = it },
        onCallActive = ::routeAudio,
        onCallEnded = ::releaseAudio,
    )

    fun start() {
        if (started || !granted(Manifest.permission.READ_PHONE_STATE)) return
        started = runCatching { monitor.start() }
            .onFailure { AppLogger.log("Call", "!! Could not watch the call state: $it") }
            .isSuccess
    }

    fun stop() {
        if (started) runCatching { monitor.stop() }
        started = false
        isRinging = false
        releaseAudio()
    }

    fun answer() {
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) {
            AppLogger.log("Call", "!! Cannot answer - the permission to answer calls is not granted")
            return
        }
        runCatching { monitor.answer() }.onFailure { AppLogger.log("Call", "!! Answering failed: $it") }
    }

    fun silence() {
        runCatching { monitor.silenceRinger() }.onFailure { AppLogger.log("Call", "!! Silencing failed: $it") }
    }

    private fun routeAudio() {
        routeJob?.cancel()
        routeJob = scope.launch {
            for (delayMs in ROUTE_ATTEMPTS_MS) {
                delay(delayMs)
                if (runCatching { router.routeCallToPreferredDevice() }.getOrDefault(false)) break
            }
        }
    }

    private fun releaseAudio() {
        routeJob?.cancel()
        routeJob = null
        runCatching { router.clearCommunicationDevice() }
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
