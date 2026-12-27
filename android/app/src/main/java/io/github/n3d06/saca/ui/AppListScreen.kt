package io.github.n3d06.saca.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.n3d06.saca.R
import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.AppStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppListScreen(state: UiState, viewModel: MainViewModel) {
    val query = viewModel.query
    val shown = remember(state.apps, state.tab, query) { filterApps(state.apps, state.tab, query) }
    val targets = remember(state.apps, state.selected, state.tab) {
        actionTargets(state.apps, state.selected, state.tab)
    }
    var confirming by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = query.isNotEmpty() || state.selected.isNotEmpty()) {
        if (query.isNotEmpty()) viewModel.query = "" else viewModel.clearSelection()
    }

    val listState = rememberLazyListState()
    var shownTab by rememberSaveable { mutableStateOf(state.tab) }
    LaunchedEffect(state.tab) {
        if (shownTab != state.tab) {
            shownTab = state.tab
            listState.scrollToItem(0)
        }
    }

    val header: @Composable () -> Unit = {
        ListHeader(
            state = state,
            query = query,
            onQuery = { viewModel.query = it },
            shown = shown,
            onTab = viewModel::selectTab,
            onToggleAll = { viewModel.toggleAll(shown) },
        )
    }
    // On short windows or with large text, a fixed header would leave no room for the list.
    val configuration = LocalConfiguration.current
    val fixedHeader = configuration.screenHeightDp >= 560 * configuration.fontScale

    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.list_title)) },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.refreshing && state.run == null) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.list_refresh))
                    }
                },
            )
        },
        bottomBar = {
            if (targets.isNotEmpty()) {
                SelectionBar(
                    count = targets.size,
                    hidden = targets.size - shown.count { it.packageName in state.selected },
                    restoring = state.tab.restores,
                    enabled = state.run == null,
                    onClear = viewModel::clearSelection,
                    onAction = { confirming = true },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.refreshing) {
                val refreshing = stringResource(R.string.list_refreshing)
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().semantics { contentDescription = refreshing },
                )
            }
            if (fixedHeader) header()
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
                if (!fixedHeader) item(key = "header") { header() }
                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(emptyMessage(state.tab, query)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                items(shown, key = { "app:${it.packageName}" }) { app ->
                    AppRow(app, app.packageName in state.selected) { viewModel.toggleApp(app.packageName) }
                }
            }
        }
    }

    if (confirming && targets.isNotEmpty() && state.run == null) {
        ConfirmDialog(
            targets = targets,
            restoring = state.tab.restores,
            onConfirm = {
                confirming = false
                viewModel.startRun()
            },
            onDismiss = { confirming = false },
        )
    }
}

@StringRes
private fun emptyMessage(tab: AppTab, query: String): Int = when {
    query.isNotBlank() -> R.string.list_empty_search
    tab == AppTab.USER -> R.string.list_empty_user
    tab == AppTab.SYSTEM -> R.string.list_empty_system
    else -> R.string.list_empty_removed
}

@Composable
private fun ListHeader(
    state: UiState,
    query: String,
    onQuery: (String) -> Unit,
    shown: List<AppEntry>,
    onTab: (AppTab) -> Unit,
    onToggleAll: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val counts = remember(state.apps) { state.apps.groupingBy { it.tab() }.eachCount() }
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            label = { Text(stringResource(R.string.list_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Filled.Clear, stringResource(R.string.list_search_clear))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppTab.entries.forEach { tab ->
                FilterChip(
                    selected = state.tab == tab,
                    onClick = { onTab(tab) },
                    label = { Text(stringResource(tab.title(), counts[tab] ?: 0)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        if (shown.isNotEmpty()) {
            TextButton(
                onClick = onToggleAll,
                modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
            ) {
                Text(
                    if (allSelected(state.selected, shown)) {
                        stringResource(R.string.list_clear_shown)
                    } else {
                        stringResource(R.string.list_select_shown, shown.size)
                    },
                )
            }
        }
    }
}

@StringRes
private fun AppTab.title(): Int = when (this) {
    AppTab.USER -> R.string.list_tab_user
    AppTab.SYSTEM -> R.string.list_tab_system
    AppTab.REMOVED -> R.string.list_tab_removed
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRow(app: AppEntry, selected: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(app)
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (app.isCritical) {
                    Tag(R.string.list_critical, colors.errorContainer, colors.onErrorContainer)
                }
                when (app.status) {
                    AppStatus.REMOVED -> Tag(R.string.list_status_removed, colors.surfaceVariant, colors.onSurfaceVariant)
                    AppStatus.DISABLED -> Tag(R.string.list_status_disabled, colors.surfaceVariant, colors.onSurfaceVariant)
                    AppStatus.ENABLED -> Unit
                }
            }
        }
        Checkbox(checked = selected, onCheckedChange = null)
    }
}

@Composable
private fun Tag(@StringRes text: Int, container: Color, content: Color) {
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    hidden: Int,
    restoring: Boolean,
    enabled: Boolean,
    onClear: () -> Unit,
    onAction: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerHigh) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Clear, stringResource(R.string.list_clear_all))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.list_selected, count), style = MaterialTheme.typography.titleMedium)
                if (hidden > 0) {
                    Text(stringResource(R.string.list_hidden, hidden), style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(
                onClick = onAction,
                enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = if (restoring) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                },
            ) {
                Text(stringResource(if (restoring) R.string.action_restore else R.string.action_remove))
            }
        }
    }
}
