package io.github.n3d06.debloatdroid.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.PairingState

class ConnectActions(
    val pair: (manual: Boolean) -> Unit,
    val retry: () -> Unit,
    val cancelPairing: () -> Unit,
    val dismissPairingError: () -> Unit,
    val openDeveloperSettings: () -> Unit,
    val openAboutPhone: () -> Unit,
    val openWifi: () -> Unit,
    val openNotifications: () -> Unit,
)

@Composable
fun ConnectScreen(state: UiState, pairing: PairingState, actions: ConnectActions) {
    var pairAgain by rememberSaveable { mutableStateOf(false) }
    val known = state.connectedBefore && state.error != AdbError.NOT_PAIRED
    val pairingShown = pairing.isActive || pairing is PairingState.Failed || pairAgain || !known

    // Back leads to the short reconnect page, when there is one. Otherwise it leaves the app as usual.
    BackHandler(enabled = pairing.isActive || (known && pairingShown)) {
        if (pairing.isActive) actions.cancelPairing()
        if (known) {
            pairAgain = false
            actions.dismissPairingError()
        }
    }

    if (pairingShown) {
        PairingContent(state, pairing, actions)
    } else {
        ReconnectContent(state, actions, onPairAgain = { pairAgain = true })
    }
}

/** For a phone that is already paired: it only needs Wireless debugging back on. */
@Composable
private fun ReconnectContent(state: UiState, actions: ConnectActions, onPairAgain: () -> Unit) {
    val (title, body) = when (state.error) {
        AdbError.SERVICE_NOT_FOUND -> R.string.connect_off_title to R.string.connect_off_body
        AdbError.CONNECTION_LOST -> R.string.connect_lost_title to R.string.connect_lost_body
        else -> R.string.connect_unknown_title to R.string.connect_unknown_body
    }
    ConnectLayout(
        bottom = {
            if (state.wifi) {
                PrimaryButton(R.string.connect_open_settings, actions.openDeveloperSettings)
            } else {
                PrimaryButton(R.string.connect_wifi_button, actions.openWifi)
            }
            SecondaryButton(R.string.connect_retry, actions.retry)
        },
    ) {
        Title(title)
        // The Wi-Fi notice below already says what to do.
        if (state.wifi) Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
        if (state.checking) StatusCard(R.string.connect_checking, null, busy = true)
        EnvironmentNotices(state, actions, wifiBelow = true)
        LinkButton(R.string.connect_pair_again, onPairAgain)
    }
}

@Composable
private fun PairingContent(state: UiState, pairing: PairingState, actions: ConnectActions) {
    val active = pairing.isActive
    ConnectLayout(
        bottom = {
            when {
                active -> {
                    PrimaryButton(R.string.connect_open_settings, actions.openDeveloperSettings)
                    SecondaryButton(R.string.connect_cancel, actions.cancelPairing)
                }
                !state.wifi -> {
                    PrimaryButton(R.string.connect_wifi_button, actions.openWifi)
                    SecondaryButton(R.string.connect_button) { actions.pair(false) }
                }
                !state.developerOptions -> {
                    PrimaryButton(R.string.connect_dev_button, actions.openAboutPhone)
                    // Some phones report this setting wrongly, so connecting stays possible.
                    SecondaryButton(R.string.connect_button) { actions.pair(false) }
                }
                else -> PrimaryButton(
                    if (pairing is PairingState.Failed) R.string.connect_retry else R.string.connect_button,
                ) { actions.pair(false) }
            }
        },
    ) {
        Title(R.string.connect_title)
        when (pairing) {
            is PairingState.WaitingForCode ->
                if (pairing.autoRead) {
                    StatusCard(R.string.pair_waiting_auto_title, R.string.pair_waiting_auto_body, busy = true)
                } else {
                    StatusCard(R.string.pair_waiting_manual_title, R.string.pair_waiting_manual_body, busy = true)
                }
            PairingState.Pairing -> StatusCard(R.string.pair_working_title, R.string.pair_working_body, busy = true)
            is PairingState.Failed ->
                StatusCard(R.string.pair_failed_title, pairing.error.pairingMessage(), isError = true)
            PairingState.Idle, PairingState.Success -> ConnectErrorCard(state)
        }
        EnvironmentNotices(state, actions, wifiBelow = !active, developerBelow = !active && state.wifi)
        if (!active) {
            Text(stringResource(R.string.connect_intro), style = MaterialTheme.typography.bodyLarge)
            Steps()
            Notice(R.string.connect_capture_title, R.string.connect_capture_body)
            LinkButton(R.string.connect_manual_button) { actions.pair(true) }
        }
    }
}

@StringRes
private fun AdbError.pairingMessage(): Int = when (this) {
    AdbError.WRONG_CODE -> R.string.pair_failed_code
    AdbError.SERVICE_NOT_FOUND -> R.string.pair_failed_service
    AdbError.NOT_PAIRED -> R.string.pair_failed_not_paired
    AdbError.CONNECTION_LOST -> R.string.pair_failed_lost
    AdbError.UNKNOWN -> R.string.pair_failed_unknown
}

/** A first launch always fails to connect, which is no news to the user. */
@Composable
private fun ConnectErrorCard(state: UiState) {
    when (state.error) {
        AdbError.NOT_PAIRED -> if (state.connectedBefore) {
            StatusCard(R.string.connect_not_paired_title, R.string.connect_not_paired_body, isError = true)
        }
        AdbError.CONNECTION_LOST ->
            StatusCard(R.string.connect_lost_title, R.string.connect_lost_body, isError = true)
        AdbError.UNKNOWN, AdbError.WRONG_CODE ->
            StatusCard(R.string.connect_unknown_title, R.string.connect_unknown_body, isError = true)
        AdbError.SERVICE_NOT_FOUND, null -> Unit
    }
}

/** The flags say which step the bottom button already offers, so it is not shown twice. */
@Composable
private fun EnvironmentNotices(
    state: UiState,
    actions: ConnectActions,
    wifiBelow: Boolean = false,
    developerBelow: Boolean = false,
) {
    if (!state.wifi) {
        Notice(
            R.string.connect_wifi_title, R.string.connect_wifi_body,
            warning = true, action = R.string.connect_wifi_button.takeUnless { wifiBelow }, onAction = actions.openWifi,
        )
    }
    if (!state.developerOptions) {
        Notice(
            R.string.connect_dev_title, R.string.connect_dev_body,
            warning = true, action = R.string.connect_dev_button.takeUnless { developerBelow }, onAction = actions.openAboutPhone,
        )
    }
    if (state.notificationsNeeded) {
        Notice(
            R.string.connect_notif_title, R.string.connect_notif_body,
            warning = true, action = R.string.connect_notif_button, onAction = actions.openNotifications,
        )
    }
}

@Composable
private fun ConnectLayout(bottom: @Composable () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { bottom() }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }
}

@Composable
private fun Title(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun PrimaryButton(@StringRes text: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(text))
    }
}

@Composable
private fun SecondaryButton(@StringRes text: Int, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(text))
    }
}

@Composable
private fun Steps() {
    val steps = listOf(
        R.string.connect_step_1,
        R.string.connect_step_2,
        R.string.connect_step_3,
        R.string.connect_step_4,
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.connect_steps_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        steps.forEachIndexed { index, step ->
            Row(
                Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    // "1" is narrower than the other digits in many fonts.
                    modifier = Modifier.widthIn(min = with(LocalDensity.current) { 18.sp.toDp() }),
                )
                Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The icon is centred on the title at every text size; the rest lines up under the title. */
@Composable
private fun CardContent(@StringRes title: Int, icon: @Composable () -> Unit, rest: (@Composable () -> Unit)?) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(24.dp)) { icon() }
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        }
        if (rest != null) {
            Column(Modifier.padding(start = 36.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { rest() }
        }
    }
}

/** Its text, not its touch area, lines up with the text above. */
@Composable
private fun LinkButton(@StringRes text: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.offset(x = (-12).dp).heightIn(min = 48.dp),
    ) { Text(stringResource(text)) }
}

@Composable
private fun StatusCard(
    @StringRes title: Int,
    @StringRes body: Int?,
    busy: Boolean = false,
    isError: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isError) colors.errorContainer else colors.primaryContainer,
            contentColor = if (isError) colors.onErrorContainer else colors.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        CardContent(
            title,
            icon = {
                if (busy) {
                    CircularProgressIndicator(
                        Modifier.size(24.dp),
                        color = colors.onPrimaryContainer,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(if (isError) Icons.Filled.Warning else Icons.Filled.Info, contentDescription = null)
                }
            },
            rest = body?.let { { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) } },
        )
    }
}

@Composable
private fun Notice(
    @StringRes title: Int,
    @StringRes body: Int,
    warning: Boolean = false,
    @StringRes action: Int? = null,
    onAction: () -> Unit = {},
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        CardContent(
            title,
            icon = {
                Icon(
                    if (warning) Icons.Filled.Warning else Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                OutlinedButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(action))
                }
            }
        }
    }
}
