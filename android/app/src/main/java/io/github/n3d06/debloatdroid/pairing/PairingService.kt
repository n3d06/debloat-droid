package io.github.n3d06.debloatdroid.pairing

import android.app.Activity
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.DebloatDroidApp
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.AdbException
import io.github.n3d06.debloatdroid.core.PairingState
import io.github.n3d06.debloatdroid.core.PairingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Gets the pairing code from the screen or from a notification reply, then pairs and connects.
 * All state is confined to the main thread.
 */
class PairingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val adb get() = (application as DebloatDroidApp).adb
    private lateinit var notifications: PairingNotifications

    private var session: Job? = null
    private var lastStartId = 0
    private var projection: MediaProjection? = null
    private var screen: ScreenReader? = null
    private val typedCode = MutableStateFlow<String?>(null)
    private val confirmer = CodeConfirmer()
    private val rejected = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        notifications = PairingNotifications(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_START -> begin(intent)
            ACTION_CODE -> onReply(intent)
            ACTION_STOP -> {
                session?.cancel()
                end(PairingState.Idle)
            }
            else -> if (session?.isActive != true) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        stopCapture()
        val state = PairingStatus.state.value
        if (state is PairingState.WaitingForCode || state is PairingState.Pairing) {
            PairingStatus.state.value = PairingState.Idle
        }
        super.onDestroy()
    }

    private fun begin(intent: Intent) {
        session?.cancel()
        stopCapture()
        typedCode.value = null
        confirmer.reset()
        rejected.clear()
        notifications.cancelResult()

        val consent = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        if (consent == null || resultCode != Activity.RESULT_OK || !startCapture(resultCode, consent)) {
            goForeground(notifications.waiting(autoRead = false, problem = null, alert = true), MANUAL_TYPE)
        }
        PairingStatus.state.value = PairingState.WaitingForCode(autoRead = screen != null)
        session = scope.launch { end(pairAndConnect()) }
    }

    private suspend fun pairAndConnect(): PairingState {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var lastError = AdbError.SERVICE_NOT_FOUND
        repeat(MAX_ATTEMPTS) { attempt ->
            if (attempt > 0) showWaiting(problemText(lastError))
            val code = withTimeoutOrNull(deadline - SystemClock.elapsedRealtime()) { nextCode() }
                ?: return PairingState.Failed(lastError)
            showPairing()
            try {
                adb.pair(code)
                stopCapture()
                return connect()
            } catch (e: AdbException) {
                lastError = e.error
                // Settings shows a new code each time, so a rejected one is never right again.
                if (e.error == AdbError.WRONG_CODE) rejected += code
                confirmer.reset()
            }
        }
        return PairingState.Failed(lastError)
    }

    /** adbd can take a moment to announce its connect service after pairing. */
    private suspend fun connect(): PairingState {
        var lastError = AdbError.SERVICE_NOT_FOUND
        val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            repeat(CONNECT_ATTEMPTS) {
                try {
                    adb.connect()
                    return@withTimeoutOrNull true
                } catch (e: AdbException) {
                    lastError = e.error
                    delay(CONNECT_RETRY_MS)
                }
            }
            false
        }
        return if (connected == true) PairingState.Success else PairingState.Failed(lastError)
    }

    private suspend fun nextCode(): String {
        while (true) {
            typedCode.value?.let {
                typedCode.value = null
                return it
            }
            screen?.read()?.let { lines ->
                val code = PairingCodeExtractor.extract(lines, rejected, notifications.ownTexts)
                confirmer.confirm(code)?.let { return it }
            }
            withTimeoutOrNull(FRAME_INTERVAL_MS) { typedCode.first { it != null } }
        }
    }

    private fun onReply(intent: Intent) {
        if (session?.isActive != true) {
            stopSelf(lastStartId)
            return
        }
        val digits = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)
            ?.filter { it in '0'..'9' }?.toString().orEmpty()
        // Both branches post the notification again, which clears the reply spinner.
        if (digits.length == 6) {
            typedCode.value = digits
            notifications.show(PairingNotifications.ONGOING_ID, notifications.pairing())
        } else if (PairingStatus.state.value is PairingState.Pairing) {
            showPairing()
        } else {
            showWaiting(R.string.pairing_problem_format)
        }
    }

    private fun showWaiting(@StringRes problem: Int?, alert: Boolean = problem != null) {
        val autoRead = screen != null
        PairingStatus.state.value = PairingState.WaitingForCode(autoRead)
        notifications.show(
            PairingNotifications.ONGOING_ID, notifications.waiting(autoRead, problem, alert),
        )
    }

    private fun showPairing() {
        PairingStatus.state.value = PairingState.Pairing
        notifications.show(PairingNotifications.ONGOING_ID, notifications.pairing())
    }

    private fun problemText(error: AdbError) = when (error) {
        AdbError.WRONG_CODE -> R.string.pairing_problem_wrong_code
        AdbError.SERVICE_NOT_FOUND -> R.string.pairing_problem_not_found
        else -> R.string.pairing_problem_other
    }

    private fun end(state: PairingState) {
        stopCapture()
        PairingStatus.state.value = state
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (state != PairingState.Idle) {
            val result = notifications.result(success = state == PairingState.Success)
            notifications.show(PairingNotifications.RESULT_ID, result)
        }
        stopSelf(lastStartId)
    }

    // ---- Screen capture ----

    private val projectionCallback = object : MediaProjection.Callback() {
        /** The user or the system stopped the capture: carry on with manual entry. */
        override fun onStop() {
            if (projection == null) return
            stopCapture()
            if (PairingStatus.state.value is PairingState.WaitingForCode) {
                goForeground(notifications.waiting(autoRead = false, problem = null, alert = true), MANUAL_TYPE)
                PairingStatus.state.value = PairingState.WaitingForCode(autoRead = false)
            } else {
                goForeground(notifications.pairing(), MANUAL_TYPE)
            }
        }
    }

    /** Returns false when capture is not possible; the caller then uses manual entry. */
    private fun startCapture(resultCode: Int, consent: Intent): Boolean = try {
        // The foreground type must be set before getMediaProjection.
        goForeground(
            notifications.waiting(autoRead = true, problem = null, alert = true),
            MANUAL_TYPE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        val newProjection = checkNotNull(
            getSystemService(MediaProjectionManager::class.java).getMediaProjection(resultCode, consent),
        )
        projection = newProjection
        newProjection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        screen = ScreenReader(this, newProjection)
        true
    } catch (_: RuntimeException) { // SecurityException: consent missing, expired or already used
        stopCapture()
        false
    }

    private fun stopCapture() {
        screen?.close()
        screen = null
        val old = projection ?: return
        projection = null
        old.unregisterCallback(projectionCallback)
        old.stop()
    }

    private fun goForeground(notification: Notification, type: Int) =
        startForeground(PairingNotifications.ONGOING_ID, notification, type)

    companion object {
        internal const val ACTION_CODE = "io.github.n3d06.debloatdroid.pairing.CODE"
        internal const val ACTION_STOP = "io.github.n3d06.debloatdroid.pairing.STOP"
        internal const val KEY_CODE = "code"
        private const val ACTION_START = "io.github.n3d06.debloatdroid.pairing.START"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "projection_data"

        private const val MANUAL_TYPE = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        private const val TIMEOUT_MS = 3 * 60_000L
        private const val FRAME_INTERVAL_MS = 500L
        private const val MAX_ATTEMPTS = 5
        private const val CONNECT_TIMEOUT_MS = 40_000L
        private const val CONNECT_ATTEMPTS = 5
        private const val CONNECT_RETRY_MS = 1_000L

        /** projectionData null = manual entry only. Call while the app is in the foreground. */
        fun start(context: Context, resultCode: Int, projectionData: Intent?) {
            val intent = Intent(context, PairingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, projectionData)
            ContextCompat.startForegroundService(context, intent)
        }

        fun startManual(context: Context) = start(context, Activity.RESULT_CANCELED, null)

        fun stop(context: Context) {
            val intent = Intent(context, PairingService::class.java)
            try {
                // Queued behind a pending start, so the service still enters the foreground first.
                context.startService(Intent(intent).setAction(ACTION_STOP))
            } catch (_: IllegalStateException) { // not allowed from the background
                context.stopService(intent)
            }
        }
    }
}
