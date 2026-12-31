package io.github.n3d06.debloatdroid.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Finds the ports of this device's adbd through mDNS. Replaces the library's AdbMdns, which crashes on
 * a null host, never retries a failed resolve and can leave discovery running.
 */
internal class AdbServiceFinder(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)

    /** Returns null if this device does not advertise [type] within [timeoutMs]. */
    suspend fun findPort(type: String, timeoutMs: Long): Int? = withTimeoutOrNull(timeoutMs) {
        val queue = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val live = ConcurrentHashMap.newKeySet<String>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                live.add(info.serviceName)
                queue.trySend(info)
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                live.remove(info.serviceName)
            }

            override fun onStartDiscoveryFailed(type: String, code: Int) {
                queue.close(IOException("mDNS discovery failed: $code"))
            }

            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            var port: Int? = null
            while (port == null) {
                val service = queue.receive()
                if (service.serviceName !in live) continue
                port = resolve(service)?.takeIf(::isOurs)?.port
                if (port == null) {
                    // The resolve failed or returned a stale port: try again after the others.
                    delay(RETRY_DELAY_MS)
                    queue.trySend(service)
                }
            }
            port
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION") // The replacement needs API 34
    private suspend fun resolve(service: NsdServiceInfo): NsdServiceInfo? =
        withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : NsdManager.ResolveListener {
                    override fun onServiceResolved(info: NsdServiceInfo) = continuation.resume(info)
                    override fun onResolveFailed(info: NsdServiceInfo, code: Int) = continuation.resume(null)
                }
                continuation.invokeOnCancellation {
                    if (Build.VERSION.SDK_INT >= 34) runCatching { nsd.stopServiceResolution(listener) }
                }
                nsd.resolveService(service, listener)
            }
        }

    /** Other devices on the network advertise too, and mDNS caches can hold ports adbd has left. */
    private fun isOurs(info: NsdServiceInfo): Boolean {
        val local = NetworkInterface.getNetworkInterfaces().asSequence().flatMap { it.inetAddresses.asSequence() }.toSet()
        return addressesOf(info).any { it in local } && isListening(info.port)
    }

    @Suppress("DEPRECATION")
    private fun addressesOf(info: NsdServiceInfo): List<InetAddress> =
        if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)

    private fun isListening(port: Int): Boolean = try {
        ServerSocket().use { it.bind(InetSocketAddress(LOOPBACK, port), 1) }
        false
    } catch (_: IOException) {
        true
    }

    companion object {
        const val PAIRING = "_adb-tls-pairing._tcp"
        const val CONNECT = "_adb-tls-connect._tcp"
        private const val RESOLVE_TIMEOUT_MS = 3_000L
        private const val RETRY_DELAY_MS = 300L
    }
}
