package io.github.n3d06.debloatdroid.core

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// ---- ADB ----

enum class AdbState { DISCONNECTED, CONNECTING, CONNECTED }

data class ShellResult(val exitCode: Int, val output: String) {
    val ok: Boolean get() = exitCode == 0
}

enum class AdbError {
    /** This app's key is unknown to adbd: the user must pair. */
    NOT_PAIRED,
    /** mDNS found no service: wireless debugging (or the pairing dialog) is not open. */
    SERVICE_NOT_FOUND,
    /** adbd rejected the pairing code. */
    WRONG_CODE,
    CONNECTION_LOST,
    UNKNOWN,
}

class AdbException(val error: AdbError, message: String? = null, cause: Throwable? = null) :
    Exception(message ?: error.name, cause)

/** Every suspend function is main-safe, cancellable, and throws only [AdbException]. */
interface AdbClient {
    val state: StateFlow<AdbState>

    /** Finds the open pairing dialog's port on this device and pairs. Does not connect. */
    suspend fun pair(code: String)

    /** Connects to this device's adbd. No-op when already connected. */
    suspend fun connect()

    /** Asks adbd for a sign of life over the current connection. Never opens a new one. */
    suspend fun isAlive(): Boolean

    /** Runs a command as the shell user. Merges stderr into output. */
    suspend fun shell(command: String): ShellResult

    suspend fun disconnect()
}

// ---- Pairing flow (written by PairingService, read by the UI) ----

sealed interface PairingState {
    data object Idle : PairingState
    /** Watching the screen for a code; [autoRead] is false when only manual entry is available. */
    data class WaitingForCode(val autoRead: Boolean) : PairingState
    data object Pairing : PairingState
    /** Paired and connected. */
    data object Success : PairingState
    data class Failed(val error: AdbError) : PairingState
}

object PairingStatus {
    val state = MutableStateFlow<PairingState>(PairingState.Idle)
}

// ---- Packages ----

enum class AppStatus { ENABLED, DISABLED, REMOVED }

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val status: AppStatus,
    /** Removing it commonly breaks the device. */
    val isCritical: Boolean,
    /** Set for known ad, tracking or promotional apps that are fine to suggest for removal. */
    val junk: JunkInfo? = null,
    /** Lets the UI read the icon from the APK when PackageManager hides the app. */
    val apkPath: String? = null,
)

/** @param losesFeature removing it takes away something a few people do use */
data class JunkInfo(@param:StringRes val description: Int, val losesFeature: Boolean)

/** @param lastUsed epoch milliseconds, 0 when Android has no record of use */
data class AppStats(val sizeBytes: Long, val lastUsed: Long)

enum class RunMode { REMOVE, DISABLE, RESTORE }

sealed interface ActionResult {
    data object Success : ActionResult
    /** Uninstall was refused, so the app was disabled instead. */
    data object DisabledInstead : ActionResult
    data class Failure(val message: String) : ActionResult
}

/** Main-safe. Functions throw [AdbException] only if the ADB connection fails. */
interface PackageRepository {
    /** All packages for user 0, including system apps removed for this user. Sorted by label. */
    suspend fun list(): List<AppEntry>

    /** pm uninstall --user 0, falling back to pm disable-user. Refuses this app itself. */
    suspend fun remove(packageName: String): ActionResult

    /** pm disable-user --user 0: keeps the app and its data. Refuses this app itself. */
    suspend fun disable(packageName: String): ActionResult

    /** Reinstalls a removed system app, or re-enables a disabled app. */
    suspend fun restore(packageName: String): ActionResult
}
