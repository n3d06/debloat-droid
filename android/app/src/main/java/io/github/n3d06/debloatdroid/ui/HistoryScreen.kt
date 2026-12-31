package io.github.n3d06.debloatdroid.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.core.RunMode
import io.github.n3d06.debloatdroid.data.HistoryBatch
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(state: UiState, onUndo: (HistoryBatch) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.history.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            items(state.history, key = { it.time }) { BatchCard(it, state, onUndo) }
        }
    }
}

@Composable
private fun BatchCard(batch: HistoryBatch, state: UiState, onUndo: (HistoryBatch) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(
                    when (batch.mode) {
                        RunMode.REMOVE -> R.string.history_removed
                        RunMode.DISABLE -> R.string.history_disabled
                        RunMode.RESTORE -> R.string.history_restored
                    },
                    batch.apps.size,
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                remember(batch.time) {
                    val time = Date(batch.time)
                    DateFormat.getMediumDateFormat(context).format(time) + " · " +
                        DateFormat.getTimeFormat(context).format(time)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text(batch.apps.joinToString { it.label }, style = MaterialTheme.typography.bodyMedium)
            if (batch.mode != RunMode.RESTORE) {
                val undoable = remember(batch, state.apps) { restorable(batch, state.apps).size }
                val gone = remember(batch, state.apps) {
                    val known = state.apps.mapTo(HashSet()) { it.packageName }
                    batch.apps.count { it.packageName !in known }
                }
                if (gone > 0) {
                    Text(
                        stringResource(R.string.history_gone, gone),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (undoable > 0) {
                    FilledTonalButton(
                        onClick = { onUndo(batch) },
                        enabled = state.run == null,
                        modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.history_undo, undoable)) }
                }
            }
        }
    }
}
