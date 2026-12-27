package io.github.n3d06.saca.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.n3d06.saca.SacaApp
import io.github.n3d06.saca.core.AdbError
import io.github.n3d06.saca.core.AdbException
import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.PairingState
import io.github.n3d06.saca.core.PairingStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { CONNECTING, NOT_CONNECTED, LOADING, LIST }

data class UiState(
    val phase: Phase = Phase.CONNECTING,
    val error: AdbError? = null,
    /** This phone has connected before, so a missing service means debugging is off, not unpaired. */
    val connectedBefore: Boolean = false,
    /** Retrying in the background while the connect screen stays usable. */
    val checking: Boolean = false,
    val refreshing: Boolean = false,
    val wifi: Boolean = true,
    val developerOptions: Boolean = true,
    val notificationsNeeded: Boolean = false,
    val apps: List<AppEntry> = emptyList(),
    val tab: AppTab = AppTab.USER,
    val selected: Set<String> = emptySet(),
    val run: RunState? = null,
)

val PairingState.isActive: Boolean
    get() = this is PairingState.WaitingForCode || this == PairingState.Pairing

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val adb = (app as SacaApp).adb
    private val packages = (app as SacaApp).packages
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)

    private val _ui = MutableStateFlow(
        UiState(connectedBefore = prefs.getBoolean(KEY_CONNECTED, false), wifi = hasWifi()),
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    // Compose state rather than a flow: a text field needs its value back in the same frame.
    var query by mutableStateOf("")

    /** Remembers the choice while the permission dialog is open. */
    var manualPairing = false
        private set

    private var connectJob: Job? = null

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        private val networks = mutableSetOf<Network>()

        override fun onAvailable(network: Network) {
            networks += network
            _ui.update { it.copy(wifi = true) }
        }

        override fun onLost(network: Network) {
            networks -= network
            val connected = networks.isNotEmpty()
            _ui.update { it.copy(wifi = connected) }
        }
    }

    init {
        connectivity.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
            wifiCallback,
        )
        viewModelScope.launch {
            // The first value is old news; connect() below covers it.
            PairingStatus.state.drop(1).collect { if (it == PairingState.Success) connect() }
        }
        connect()
    }

    override fun onCleared() {
        connectivity.unregisterNetworkCallback(wifiCallback)
    }

    fun onResume() {
        val developerOptions = Settings.Global.getInt(
            getApplication<Application>().contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0,
        ) != 0
        val notifications = NotificationManagerCompat.from(getApplication<Application>()).areNotificationsEnabled()
        _ui.update {
            it.copy(
                developerOptions = developerOptions,
                notificationsNeeded = it.notificationsNeeded && !notifications,
            )
        }
        val state = _ui.value
        if (state.phase == Phase.NOT_CONNECTED && state.connectedBefore && state.run == null &&
            state.error != AdbError.NOT_PAIRED && !PairingStatus.state.value.isActive &&
            connectJob?.isActive != true
        ) {
            connect(quiet = true)
        }
    }

    fun connect(quiet: Boolean = false) {
        connectJob?.cancel()
        _ui.update {
            if (quiet) it.copy(checking = true) else it.copy(phase = Phase.CONNECTING, checking = false)
        }
        connectJob = viewModelScope.launch { connectAndLoad() }
    }

    fun refresh() {
        connectJob?.cancel()
        _ui.update { it.copy(refreshing = true) }
        connectJob = viewModelScope.launch { connectAndLoad() }
    }

    private suspend fun connectAndLoad() {
        try {
            adb.connect()
            // An old pairing failure must not reappear when the connection drops later.
            if (PairingStatus.state.value is PairingState.Failed) PairingStatus.state.value = PairingState.Idle
            prefs.edit { putBoolean(KEY_CONNECTED, true) }
            _ui.update {
                it.copy(
                    phase = if (it.phase == Phase.LIST) Phase.LIST else Phase.LOADING,
                    connectedBefore = true,
                    notificationsNeeded = false,
                )
            }
            val self = getApplication<Application>().packageName
            val apps = packages.list().filter { it.packageName != self }
            val names = apps.mapTo(HashSet()) { it.packageName }
            _ui.update {
                it.copy(
                    phase = Phase.LIST,
                    error = null,
                    checking = false,
                    refreshing = false,
                    apps = apps,
                    selected = it.selected intersect names,
                )
            }
        } catch (e: AdbException) {
            _ui.update {
                it.copy(phase = Phase.NOT_CONNECTED, error = e.error, checking = false, refreshing = false)
            }
        }
    }

    /** Leaves the connection to the pairing service while the user pairs. */
    fun onPairingRequested(manual: Boolean) {
        manualPairing = manual
        connectJob?.cancel()
        _ui.update { it.copy(checking = false, notificationsNeeded = false) }
    }

    fun onNotificationsNeeded() = _ui.update { it.copy(notificationsNeeded = true) }

    fun selectTab(tab: AppTab) = _ui.update { it.copy(tab = tab) }

    fun toggleApp(packageName: String) = _ui.update { it.copy(selected = toggle(it.selected, packageName)) }

    fun toggleAll(shown: List<AppEntry>) = _ui.update { it.copy(selected = toggleShown(it.selected, shown)) }

    fun clearSelection() = _ui.update { it.copy(selected = emptySet()) }

    fun startRun() {
        val state = _ui.value
        val targets = actionTargets(state.apps, state.selected, state.tab)
        if (targets.isEmpty() || state.run != null) return
        val restoring = state.tab.restores
        connectJob?.cancel()
        _ui.update { it.copy(refreshing = false, run = RunState(restoring, targets)) }
        viewModelScope.launch {
            var lost = false
            try {
                adb.connect()
                for (app in targets) {
                    if (_ui.value.run?.cancelRequested == true) break
                    val result =
                        if (restoring) packages.restore(app.packageName) else packages.remove(app.packageName)
                    updateRun { it.record(result) }
                }
            } catch (_: AdbException) {
                lost = true
            }
            updateRun { it.copy(finished = true, connectionLost = lost) }
            // Whatever was not reached stays selected, ready for another try.
            _ui.update { s ->
                s.copy(selected = s.run?.unprocessed.orEmpty().mapTo(HashSet()) { it.packageName })
            }
            if (!lost) refresh()
        }
    }

    fun cancelRun() = updateRun { it.copy(cancelRequested = true) }

    fun dismissRun() {
        val run = _ui.value.run ?: return
        if (!run.finished) return
        _ui.update { it.copy(run = null) }
        if (run.connectionLost) connect()
    }

    private fun updateRun(change: (RunState) -> RunState) = _ui.update { it.copy(run = it.run?.let(change)) }

    @Suppress("DEPRECATION") // Only for the first value; the callback takes over from there.
    private fun hasWifi(): Boolean = connectivity.allNetworks.any {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private companion object {
        const val KEY_CONNECTED = "connected_before"
    }
}
