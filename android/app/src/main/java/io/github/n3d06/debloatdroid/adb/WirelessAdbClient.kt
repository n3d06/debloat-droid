package io.github.n3d06.debloatdroid.adb

import android.content.Context
import android.os.Build
import android.os.SystemClock
import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbConnection
import io.github.muntashirakon.adb.AdbPairingRequiredException
import io.github.muntashirakon.adb.PairingConnectionCtx
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.AdbException
import io.github.n3d06.debloatdroid.core.AdbState
import io.github.n3d06.debloatdroid.core.ShellResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** adbd listens on every interface, so loopback works and does not depend on the Wi-Fi address. */
internal const val LOOPBACK = "127.0.0.1"

class WirelessAdbClient(context: Context) : AdbClient {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val finder = AdbServiceFinder(context)

    // Loaded once: libadb 3.1.1 caches the first key it sees in a static SSLContext.
    private val identity by lazy { AdbIdentity.loadOrCreate(File(context.noBackupFilesDir, "adb_identity")) }

    @Volatile
    private var connection: AdbConnection? = null
    private var justPairedUntil = 0L

    private val _state = MutableStateFlow(AdbState.DISCONNECTED)
    override val state: StateFlow<AdbState> = _state.asStateFlow()

    override suspend fun pair(code: String) = exclusive {
        if (code.length != 6 || code.any { it !in '0'..'9' }) {
            throw AdbException(AdbError.WRONG_CODE, "The pairing code must be 6 digits")
        }
        val port = findPort(AdbServiceFinder.PAIRING)
        val session = PairingConnectionCtx(
            LOOPBACK, port, code.toByteArray(), identity.privateKey, identity.certificate, DEVICE_NAME,
        )
        // start() ignores interrupts, so it runs outside this coroutine and close() unblocks it.
        val exchange = scope.async { session.start() }
        try {
            withTimeoutOrNull(PAIR_TIMEOUT_MS) { exchange.await() }
                ?: throw AdbException(AdbError.CONNECTION_LOST, "Pairing timed out")
        } catch (e: IOException) {
            throw AdbException(pairingError(e), cause = e)
        } finally {
            runCatching { session.close() } // 3.1.1 throws an NPE if the handshake had not finished
        }
        justPairedUntil = SystemClock.elapsedRealtime() + KEY_SAVE_GRACE_MS
    }

    override suspend fun connect() {
        exclusive { ensureConnected() }
    }

    override suspend fun isAlive(): Boolean = exclusive {
        val link = connection ?: return@exclusive false
        val alive = try {
            withTimeoutOrNull(ALIVE_TIMEOUT_MS) { runInterruptible { execute(link, "true").ok } } == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!alive) drop(link)
        alive
    }

    override suspend fun shell(command: String): ShellResult = exclusive {
        // libadb 3.1.1 overflows its buffer on non-ASCII destinations.
        if (command.any { it.code !in 1..127 }) {
            throw AdbException(AdbError.UNKNOWN, "Only ASCII commands are supported")
        }
        // A dead link is replaced here, before anything is sent. Later failures are never retried,
        // because the command may already have run.
        val link = ensureConnected()
        try {
            withTimeoutOrNull(SHELL_TIMEOUT_MS) { runInterruptible { execute(link, command) } }
                ?: throw AdbException(AdbError.UNKNOWN, "The command timed out").also { drop(link) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AdbException) {
            throw e
        } catch (e: Exception) {
            drop(link)
            throw AdbException(AdbError.CONNECTION_LOST, cause = e)
        }
    }

    override suspend fun disconnect() {
        drop(connection) // First without the lock, to abort a running command
        exclusive { drop(connection) }
    }

    /** Runs [block] alone, off the main thread, and lets only [AdbException] and cancellation out. */
    private suspend fun <T> exclusive(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            mutex.withLock { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AdbException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw AdbException(AdbError.UNKNOWN, cause = e)
        }
    }

    private suspend fun findPort(type: String): Int = finder.findPort(type, DISCOVERY_TIMEOUT_MS)
        ?: throw AdbException(AdbError.SERVICE_NOT_FOUND)

    private suspend fun ensureConnected(): AdbConnection {
        connection?.let { if (it.isConnectionEstablished) return it else drop(it) }
        _state.value = AdbState.CONNECTING
        try {
            while (true) {
                try {
                    return openConnection()
                } catch (e: AdbException) {
                    // Android saves a newly paired key shortly after the pairing exchange ends.
                    if (e.error != AdbError.NOT_PAIRED || SystemClock.elapsedRealtime() >= justPairedUntil) throw e
                    delay(500)
                }
            }
        } finally {
            if (connection == null) _state.value = AdbState.DISCONNECTED
        }
    }

    private suspend fun openConnection(): AdbConnection {
        val port = findPort(AdbServiceFinder.CONNECT)
        var link: AdbConnection? = null
        try {
            val connected = runInterruptible {
                val created = AdbConnection.create(
                    LOOPBACK, port, identity.privateKey, identity.certificate, Build.VERSION.SDK_INT,
                )
                link = created
                created.setDeviceName(DEVICE_NAME)
                created.connect(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS, true)
            }
            if (!connected) throw AdbException(AdbError.CONNECTION_LOST, "adbd did not answer")
        } catch (e: Exception) {
            link?.let(::closeInBackground)
            throw when (e) {
                is AdbPairingRequiredException, is AdbAuthenticationFailedException ->
                    AdbException(AdbError.NOT_PAIRED, cause = e)
                is IOException -> AdbException(AdbError.CONNECTION_LOST, cause = e)
                else -> e
            }
        }
        return link!!.also(::adopt)
    }

    @Synchronized
    private fun adopt(link: AdbConnection) {
        connection = link
        _state.value = AdbState.CONNECTED
        // libadb has no callback for a lost link.
        scope.launch {
            while (connection === link && link.isConnectionEstablished) delay(LINK_CHECK_MS)
            drop(link)
        }
    }

    @Synchronized
    private fun drop(link: AdbConnection?) {
        if (link == null || connection !== link) return
        connection = null
        _state.value = AdbState.DISCONNECTED
        closeInBackground(link)
    }

    /** close() joins the library's reader thread, which may be slow to notice. */
    private fun closeInBackground(link: AdbConnection) {
        thread(isDaemon = true, name = "adb-close") { runCatching { link.close() } }
    }

    private fun execute(link: AdbConnection, command: String): ShellResult {
        val token = "done" + UUID.randomUUID().toString().replace("-", "")
        val stream = link.open("shell:" + wrapShellCommand(command, token))
        try {
            val output = ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            var tail = ""
            // Stops at the marker instead of EOF: in libadb 3.1.1 a read can block forever at EOF.
            while (parseShellOutput(tail, token) == null) {
                val count = stream.read(chunk, 0, chunk.size)
                if (count < 0) throw IOException("The stream ended before the command finished")
                output.write(chunk, 0, count)
                tail = (tail + String(chunk, 0, count, Charsets.ISO_8859_1)).takeLast(TAIL_LENGTH)
            }
            return checkNotNull(parseShellOutput(output.toString("UTF-8"), token))
        } catch (e: IOException) {
            // The library hides interrupts, which runInterruptible needs to see.
            throw e.cause as? InterruptedException ?: e
        } finally {
            runCatching { stream.close() }
        }
    }

    /** adbd does not report a wrong code; it drops the link after the TLS handshake. */
    private fun pairingError(e: IOException): AdbError {
        val causes = generateSequence<Throwable>(e) { it.cause }.take(10).toList()
        return when {
            causes.any { it is ConnectException } -> AdbError.SERVICE_NOT_FOUND
            causes.any { it is SSLHandshakeException || it is ReflectiveOperationException } -> AdbError.UNKNOWN
            else -> AdbError.WRONG_CODE
        }
    }

    private companion object {
        // Shown under paired devices; Android cuts the name at the first space.
        const val DEVICE_NAME = "Debloat-Droid"
        const val DISCOVERY_TIMEOUT_MS = 10_000L
        const val PAIR_TIMEOUT_MS = 15_000L
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val SHELL_TIMEOUT_MS = 120_000L
        const val ALIVE_TIMEOUT_MS = 3_000L
        const val KEY_SAVE_GRACE_MS = 5_000L
        const val LINK_CHECK_MS = 2_000L
        const val TAIL_LENGTH = 64
    }
}
