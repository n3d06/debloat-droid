package io.github.n3d06.saca.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.n3d06.saca.R
import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.RunMode

@Composable
fun ConfirmDialog(
    targets: List<AppEntry>,
    mode: RunMode,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (critical, others) = if (mode == RunMode.RESTORE) {
        emptyList<AppEntry>() to targets
    } else {
        targets.partition { it.isCritical }
    }
    var accepted by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when (mode) {
                        RunMode.REMOVE -> R.string.confirm_remove_title
                        RunMode.DISABLE -> R.string.confirm_disable_title
                        RunMode.RESTORE -> R.string.confirm_restore_title
                    },
                    targets.size,
                ),
            )
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (critical.isNotEmpty()) {
                    item { CriticalWarning(critical, accepted) { accepted = it } }
                }
                when (mode) {
                    RunMode.RESTORE -> item { Text(stringResource(R.string.confirm_restore_note)) }
                    RunMode.DISABLE -> item { Text(stringResource(R.string.confirm_disable_note)) }
                    RunMode.REMOVE -> {
                        if (targets.any { !it.isSystem }) item { Text(stringResource(R.string.confirm_user_note)) }
                        if (targets.any { it.isSystem }) item { Text(stringResource(R.string.confirm_system_note)) }
                    }
                }
                if (critical.isNotEmpty() && others.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.confirm_other_title, others.size)) }
                }
                appNames(others)
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = critical.isEmpty() || accepted,
                colors = if (mode == RunMode.REMOVE) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(
                        when (mode) {
                            RunMode.REMOVE -> R.string.action_remove
                            RunMode.DISABLE -> R.string.action_disable
                            RunMode.RESTORE -> R.string.action_restore
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun CriticalWarning(critical: List<AppEntry>, accepted: Boolean, onAccepted: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null)
                SectionTitle(stringResource(R.string.confirm_critical_title, critical.size))
            }
            Text(stringResource(R.string.confirm_critical_body))
            critical.forEach { AppName(it, colors.onErrorContainer) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = accepted, role = Role.Checkbox, onValueChange = onAccepted)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked = accepted, onCheckedChange = null)
                Text(stringResource(R.string.confirm_critical_check), Modifier.weight(1f))
            }
        }
    }
}

/** Asks before the app gives itself a permission over ADB. */
@Composable
fun UsageAccessDialog(onAllow: () -> Unit, onDecline: () -> Unit) = AlertDialog(
    onDismissRequest = onDecline,
    title = { Text(stringResource(R.string.usage_title)) },
    text = { Text(stringResource(R.string.usage_body)) },
    confirmButton = {
        TextButton(onClick = onAllow, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.usage_allow))
        }
    },
    dismissButton = {
        TextButton(onClick = onDecline, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_cancel))
        }
    },
)

@Composable
fun RunDialog(run: RunState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    if (!run.finished) KeepScreenOn()

    AlertDialog(
        onDismissRequest = { if (run.finished) onDismiss() },
        title = {
            Text(
                stringResource(
                    when {
                        run.connectionLost -> R.string.run_lost
                        run.finished && run.unprocessed.isNotEmpty() -> R.string.run_cancelled
                        run.finished -> R.string.run_done
                        run.mode == RunMode.RESTORE -> R.string.run_restoring
                        run.mode == RunMode.DISABLE -> R.string.run_disabling
                        else -> R.string.run_removing
                    },
                ),
            )
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!run.finished) item { Progress(run) }
                item { Counts(run) }
                if (run.connectionLost) item { Text(stringResource(R.string.run_lost_body)) }
                if (run.finished && run.disabledInstead > 0) {
                    item { Text(stringResource(R.string.run_disabled_note)) }
                }
                if (run.failures.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.run_failed_title)) }
                    items(run.failures) { failure ->
                        Column {
                            AppName(failure.app)
                            Text(
                                failure.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                if (run.finished && run.unprocessed.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.run_unprocessed_title, run.unprocessed.size)) }
                    appNames(run.unprocessed)
                }
            }
        },
        confirmButton = {
            if (run.finished) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(if (run.connectionLost) R.string.run_reconnect else R.string.action_close))
                }
            } else {
                TextButton(
                    onClick = onCancel,
                    enabled = !run.cancelRequested,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (run.cancelRequested) R.string.run_stopping else R.string.run_stop))
                }
            }
        },
    )
}

@Composable
private fun Progress(run: RunState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(
            progress = { run.processed.toFloat() / run.targets.size },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.run_progress, run.processed, run.targets.size))
        run.current?.let { AppName(it) }
    }
}

@Composable
private fun Counts(run: RunState) {
    Column(
        if (run.finished) {
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        } else {
            Modifier
        },
    ) {
        Text(
            stringResource(
                when (run.mode) {
                    RunMode.REMOVE -> R.string.run_count_removed
                    RunMode.DISABLE -> R.string.run_count_disabled_ok
                    RunMode.RESTORE -> R.string.run_count_restored
                },
                run.succeeded,
            ),
        )
        if (run.mode == RunMode.REMOVE) Text(stringResource(R.string.run_count_disabled, run.disabledInstead))
        Text(stringResource(R.string.run_count_failed, run.failures.size))
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private fun LazyListScope.appNames(apps: List<AppEntry>) = items(apps) { AppName(it) }

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

@Composable
private fun AppName(app: AppEntry, secondary: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Column {
        Text(app.label, style = MaterialTheme.typography.bodyMedium)
        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = secondary)
    }
}
