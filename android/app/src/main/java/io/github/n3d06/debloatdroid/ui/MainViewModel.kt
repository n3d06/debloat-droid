package io.github.n3d06.debloatdroid.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.DebloatDroidApp
import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.AdbException
import io.github.n3d06.debloatdroid.core.AdbState
import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.AppStats
import io.github.n3d06.debloatdroid.core.PairingState
import io.github.n3d06.debloatdroid.core.PairingStatus
import io.github.n3d06.debloatdroid.core.RunMode
import io.github.n3d06.debloatdroid.data.HistoryApp
import io.github.n3d06.debloatdroid.data.HistoryBatch
import io.github.n3d06.debloatdroid.data.decodeBackup
import io.github.n3d06.debloatdroid.data.encodeBackup
import io.github.n3d06.debloatdroid.data.with
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val sort: AppSort = AppSort.NAME,
    /** Empty until usage access is granted. */
    val stats: Map<String, AppStats> = emptyMap(),
    /** The sort order waiting for the user to allow usage access. */
    val sortAwaitingAccess: AppSort? = null,
    val history: List<HistoryBatch> = emptyList(),
    val showHistory: Boolean = false,
)

val PairingState.isActive: Boolean
    get() = this is PairingState.WaitingForCode || this == PairingState.Pairing

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val adb = (app as DebloatDroidApp).adb
    private val packages = (app as DebloatDroidApp).packages
    private val appStats = (app as DebloatDroidApp).appStats
    private val historyStore = (app as DebloatDroidApp).history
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
    private var statsJob: Job? = null

    /** Something happened that may have cut the connection or made it possible again. */
    private val linkEvents = Channel<Unit>(Channel.CONFLATED)

    /** Wireless debugging was switched on or off. */
    private val debuggingObserver = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            linkEvents.trySend(Unit)
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        private val networks = mutableSetOf<Network>()

        override fun onAvailable(network: Network) {
            networks += network
            _ui.update { it.copy(wifi = true) }
            linkEvents.trySend(Unit)
        }

        override fun onLost(network: Network) {
            networks -= network
            val connected = networks.isNotEmpty()
            _ui.update { it.copy(wifi = connected) }
            linkEvents.trySend(Unit)
        }
    }

    init {
        connectivity.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
            wifiCallback,
        )
        app.contentResolver.registerContentObserver(
            Settings.Global.getUriFor("adb_wifi_enabled"), false, debuggingObserver,
        )
        viewModelScope.launch {
            adb.state.collect { state ->
                if (state != AdbState.DISCONNECTED || _ui.value.phase != Phase.LIST) return@collect
                // A refresh or a run in progress reports the failure itself.
                if (mayReconnect()) leaveList()
                linkEvents.trySend(Unit)
            }
        }
        viewModelScope.launch {
            for (event in linkEvents) {
                delay(LINK_SETTLE_MS) // Android needs a moment to start or stop adbd
                recheckLink()
            }
        }
        viewModelScope.launch {
            // The first value is old news; connect() below covers it.
            PairingStatus.state.drop(1).collect { if (it == PairingState.Success) connect() }
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { historyStore.load() }
            _ui.update { it.copy(history = saved) }
        }
        connect()
    }

    override fun onCleared() {
        connectivity.unregisterNetworkCallback(wifiCallback)
        getApplication<Application>().contentResolver.unregisterContentObserver(debuggingObserver)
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
        // Back from the usage access settings
        if (_ui.value.stats.isEmpty() && _ui.value.apps.isNotEmpty()) loadStats()
        linkEvents.trySend(Unit)
    }

    /** Notices a dead connection and quietly tries to get it back. */
    private suspend fun recheckLink() {
        if (!mayReconnect()) return
        if (_ui.value.phase == Phase.LIST) {
            val alive = try {
                adb.isAlive()
            } catch (_: AdbException) {
                false
            }
            if (alive || !mayReconnect()) return
            leaveList()
        }
        // Without Wi-Fi there is no wireless debugging to find.
        if (_ui.value.wifi) connect(quiet = true)
    }

    /** Back to the connect screen. The selection stays for when the connection is back. */
    private fun leaveList() = _ui.update {
        if (it.phase != Phase.LIST) return@update it
        it.copy(
            phase = Phase.NOT_CONNECTED,
            error = AdbError.CONNECTION_LOST,
            showHistory = false,
            sortAwaitingAccess = null,
        )
    }

    private fun mayReconnect(): Boolean {
        val state = _ui.value
        return (state.phase == Phase.LIST || state.phase == Phase.NOT_CONNECTED) &&
            state.connectedBefore && state.run == null && state.error != AdbError.NOT_PAIRED &&
            !PairingStatus.state.value.isActive && connectJob?.isActive != true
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
            dismissPairingError()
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
            loadStats()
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

    fun dismissPairingError() {
        if (PairingStatus.state.value is PairingState.Failed) PairingStatus.state.value = PairingState.Idle
    }

    fun onNotificationsNeeded() = _ui.update { it.copy(notificationsNeeded = true) }

    fun selectTab(tab: AppTab) = _ui.update { it.copy(tab = tab) }

    fun toggleApp(packageName: String) = _ui.update { it.copy(selected = toggle(it.selected, packageName)) }

    fun toggleAll(shown: List<AppEntry>) = _ui.update { it.copy(selected = toggleShown(it.selected, shown)) }

    fun clearSelection() = _ui.update { it.copy(selected = emptySet()) }

    fun selectSort(sort: AppSort) {
        if (sort == AppSort.NAME || appStats.hasAccess()) {
            _ui.update { it.copy(sort = sort) }
            if (_ui.value.stats.isEmpty()) loadStats()
        } else {
            _ui.update { it.copy(sortAwaitingAccess = sort) }
        }
    }

    fun declineUsageAccess() = _ui.update { it.copy(sortAwaitingAccess = null) }

    fun allowUsageAccess() {
        val sort = _ui.value.sortAwaitingAccess ?: return
        _ui.update { it.copy(sortAwaitingAccess = null, sort = sort) }
        viewModelScope.launch {
            val granted = try {
                appStats.grantAccess()
            } catch (_: AdbException) {
                false
            }
            if (granted) {
                loadStats()
            } else {
                // Some phones do not let the shell change this; the user still can.
                toast(R.string.usage_failed)
                runCatching {
                    getApplication<Application>().startActivity(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }

    private fun loadStats() {
        if (!appStats.hasAccess()) return
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            val stats = appStats.read(_ui.value.apps.map { it.packageName })
            _ui.update { it.copy(stats = stats) }
        }
    }

    fun showHistory(show: Boolean) = _ui.update { it.copy(showHistory = show) }

    fun undo(batch: HistoryBatch) = start(RunMode.RESTORE, restorable(batch, _ui.value.apps))

    fun startRun(mode: RunMode) {
        val state = _ui.value
        start(mode, actionTargets(state.apps, state.selected, state.tab))
    }

    private fun start(mode: RunMode, targets: List<AppEntry>) {
        if (targets.isEmpty() || _ui.value.run != null) return
        connectJob?.cancel()
        _ui.update { it.copy(refreshing = false, run = RunState(mode, targets)) }
        viewModelScope.launch {
            val time = System.currentTimeMillis()
            var lost = false
            try {
                adb.connect()
                for (app in targets) {
                    if (_ui.value.run?.cancelRequested == true) break
                    val result = when (mode) {
                        RunMode.REMOVE -> packages.remove(app.packageName)
                        RunMode.DISABLE -> packages.disable(app.packageName)
                        RunMode.RESTORE -> packages.restore(app.packageName)
                    }
                    updateRun { it.record(result) }
                    if (result !is ActionResult.Failure) saveHistory(time)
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

    /** After every app, so that a killed process loses nothing. */
    private suspend fun saveHistory(time: Long) {
        val run = _ui.value.run ?: return
        val batch = HistoryBatch(time, run.mode, run.changed.map { HistoryApp(it.packageName, it.label) })
        _ui.update { it.copy(history = it.history.with(batch)) }
        val history = _ui.value.history
        withContext(Dispatchers.IO) { historyStore.save(history) }
    }

    fun exportBackup(uri: Uri) {
        val apps = _ui.value.apps
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!
                        .use { it.write(encodeBackup(apps).toByteArray()) }
                }.isSuccess
            }
            toast(if (saved) R.string.backup_saved else R.string.backup_failed)
        }
    }

    /** Only selects the apps: the user still reviews them and picks remove or disable. */
    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val names = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!
                        .use { decodeBackup(String(it.readAtMost(MAX_BACKUP_BYTES))) }
                }.getOrNull()
            }
            if (names == null) {
                toast(R.string.backup_invalid)
                return@launch
            }
            val matches = _ui.value.apps.filter { it.packageName in names && !AppTab.REMOVED.contains(it) }
            if (matches.isNotEmpty()) {
                query = ""
                _ui.update { s ->
                    s.copy(tab = AppTab.SYSTEM, selected = matches.mapTo(HashSet()) { it.packageName })
                }
            }
            toast(R.string.backup_selected, matches.size, names.size)
        }
    }

    private fun toast(@StringRes message: Int, vararg arguments: Any) {
        val app = getApplication<Application>()
        Toast.makeText(app, app.getString(message, *arguments), Toast.LENGTH_LONG).show()
    }

    fun cancelRun() = updateRun { it.copy(cancelRequested = true) }

    fun dismissRun() {
        val run = _ui.value.run ?: return
        if (!run.finished) return
        _ui.update { it.copy(run = null) }
        if (run.connectionLost) {
            leaveList()
            linkEvents.trySend(Unit)
        }
    }

    private fun updateRun(change: (RunState) -> RunState) = _ui.update { it.copy(run = it.run?.let(change)) }

    @Suppress("DEPRECATION") // Only for the first value; the callback takes over from there.
    private fun hasWifi(): Boolean = connectivity.allNetworks.any {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private companion object {
        const val LINK_SETTLE_MS = 800L
        const val MAX_BACKUP_BYTES = 1_000_000
        const val KEY_CONNECTED = "connected_before"
    }
}

private fun InputStream.readAtMost(limit: Int): ByteArray {
    val bytes = ByteArray(limit)
    var length = 0
    while (length < limit) {
        val count = read(bytes, length, limit - length)
        if (count < 0) break
        length += count
    }
    return bytes.copyOf(length)
}
