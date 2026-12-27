package io.github.n3d06.saca.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.n3d06.saca.R
import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.AppStatus

@OptIn(ExperimentalLayoutApi::class)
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
    // A text field keeps focus until told otherwise, even with the keyboard closed. The screen takes
    // it over, because Android may hand a merely cleared focus straight back to the only text field.
    val screenFocus = remember { FocusRequester() }
    val leaveSearch: () -> Unit = { screenFocus.requestFocus() }
    val keyboardOpen = WindowInsets.isImeVisible
    LaunchedEffect(keyboardOpen) { if (!keyboardOpen) leaveSearch() }
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) leaveSearch() }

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
            onRefresh = viewModel::refresh,
            onLeaveSearch = leaveSearch,
        )
    }
    // On short windows or with large text, a fixed header would leave no room for the list.
    val configuration = LocalConfiguration.current
    val fixedHeader = configuration.screenHeightDp >= 560 * configuration.fontScale

    Scaffold(
        modifier = Modifier
            .imePadding()
            .focusRequester(screenFocus)
            .focusTarget()
            .pointerInput(Unit) { detectTapGestures { leaveSearch() } },
        contentWindowInsets = WindowInsets.safeDrawing,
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
        val direction = LocalLayoutDirection.current
        Column(
            Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
            ),
        ) {
            if (state.refreshing) {
                val refreshing = stringResource(R.string.list_refreshing)
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().semantics { contentDescription = refreshing },
                )
            }
            if (fixedHeader) header()
            // The list scrolls behind the navigation bar.
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).fadingTop(),
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = padding.calculateBottomPadding()),
            ) {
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
                if (state.tab == AppTab.JUNK && shown.isNotEmpty()) {
                    item(key = "junk-note") {
                        Text(
                            stringResource(R.string.list_junk_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                items(shown, key = { "app:${it.packageName}" }, contentType = { "app" }) { app ->
                    AppRow(app, app.packageName in state.selected) {
                        leaveSearch()
                        viewModel.toggleApp(app.packageName)
                    }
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

/** Rows fade out under the search bar instead of being cut off. */
private fun Modifier.fadingTop(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val height = 16.dp.toPx()
        drawRect(
            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = height),
            size = size.copy(height = height),
            blendMode = BlendMode.DstIn,
        )
    }

@StringRes
private fun emptyMessage(tab: AppTab, query: String): Int = when {
    query.isNotBlank() -> R.string.list_empty_search
    tab == AppTab.USER -> R.string.list_empty_user
    tab == AppTab.JUNK -> R.string.list_empty_junk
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
    onRefresh: () -> Unit,
    onLeaveSearch: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchBar(
            state = state,
            query = query,
            onQuery = onQuery,
            onTab = onTab,
            onRefresh = onRefresh,
            onLeave = onLeaveSearch,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        val all = allSelected(state.selected, shown)
        val description = if (all) {
            stringResource(R.string.list_clear_shown)
        } else {
            stringResource(R.string.list_select_shown, shown.size)
        }
        // Lines up with the row checkboxes below.
        TriStateCheckbox(
            state = when {
                all -> ToggleableState.On
                shown.any { it.packageName in state.selected } -> ToggleableState.Indeterminate
                else -> ToggleableState.Off
            },
            onClick = onToggleAll,
            enabled = shown.isNotEmpty(),
            modifier = Modifier.padding(horizontal = 2.dp).semantics { contentDescription = description },
        )
    }
}

@Composable
private fun SearchBar(
    state: UiState,
    query: String,
    onQuery: (String) -> Unit,
    onTab: (AppTab) -> Unit,
    onRefresh: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(state.apps) { AppTab.entries.associateWith { state.apps.count(it::contains) } }
    // The hint doubles as the label of the current filter.
    val hint = stringResource(R.string.list_search, stringResource(state.tab.title(), counts.getValue(state.tab)))
    Surface(modifier.fillMaxWidth(), shape = CircleShape, color = colors.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .semantics { contentDescription = hint },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onLeave() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                hint,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Filled.Clear, stringResource(R.string.list_search_clear))
                }
            }
            FilterMenu(state, counts, onTab, onRefresh, onLeave)
        }
    }
}

@Composable
private fun FilterMenu(
    state: UiState,
    counts: Map<AppTab, Int>,
    onTab: (AppTab) -> Unit,
    onRefresh: () -> Unit,
    onLeave: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = {
                onLeave()
                open = true
            },
        ) {
            Icon(
                painterResource(R.drawable.ic_filter),
                stringResource(R.string.list_filter),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppTab.entries.forEach { tab ->
                DropdownMenuItem(
                    text = { Text(stringResource(tab.title(), counts.getValue(tab))) },
                    leadingIcon = { RadioButton(selected = state.tab == tab, onClick = null) },
                    onClick = {
                        open = false
                        onTab(tab)
                    },
                    modifier = Modifier.semantics { selected = state.tab == tab },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_refresh)) },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                enabled = !state.refreshing && state.run == null,
                onClick = {
                    open = false
                    onRefresh()
                },
            )
        }
    }
}

@StringRes
private fun AppTab.title(): Int = when (this) {
    AppTab.USER -> R.string.list_tab_user
    AppTab.JUNK -> R.string.list_tab_junk
    AppTab.SYSTEM -> R.string.list_tab_system
    AppTab.REMOVED -> R.string.list_tab_removed
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRow(app: AppEntry, selected: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = stringResource(R.string.list_copy_package),
                onLongClick = { copyPackageName(context, app.packageName) },
                onClick = onToggle,
            )
            .semantics { toggleableState = ToggleableState(selected) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(app)
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (app.isCritical || app.status != AppStatus.ENABLED) FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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

private fun copyPackageName(context: Context, packageName: String) {
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(packageName, packageName))
    // Android 13+ shows its own confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, context.getString(R.string.list_copied, packageName), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Tag(@StringRes text: Int, container: Color, content: Color) {
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.padding(top = 2.dp),
    ) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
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
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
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
