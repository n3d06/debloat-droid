package io.github.n3d06.debloatdroid.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.AppStats
import io.github.n3d06.debloatdroid.core.AppStatus
import io.github.n3d06.debloatdroid.core.RunMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppListScreen(
    state: UiState,
    viewModel: MainViewModel,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val query = viewModel.query
    val shown = remember(state.apps, state.tab, query, state.sort, state.stats) {
        sortApps(filterApps(state.apps, state.tab, query), state.sort, state.stats)
    }
    val targets = remember(state.apps, state.selected, state.tab) {
        actionTargets(state.apps, state.selected, state.tab)
    }
    // Not saved: it must not pop up again when the list returns after a lost connection.
    var confirming by remember { mutableStateOf<RunMode?>(null) }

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
    var shownSort by rememberSaveable { mutableStateOf(state.sort) }
    LaunchedEffect(state.tab, state.sort, state.stats) {
        if (shownTab != state.tab || shownSort != state.sort) {
            shownTab = state.tab
            shownSort = state.sort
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
            onSort = viewModel::selectSort,
            menu = {
                MoreMenu(
                    canRefresh = !state.refreshing && state.run == null,
                    onOpen = leaveSearch,
                    onRefresh = viewModel::refresh,
                    onHistory = { viewModel.showHistory(true) },
                    onExport = onExport,
                    onImport = onImport,
                )
            },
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
            AnimatedContent(
                targetState = if (targets.isEmpty()) {
                    null
                } else {
                    Selection(
                        count = targets.size,
                        hidden = targets.size - shown.count { it.packageName in state.selected },
                        restoring = state.tab.restores,
                    )
                },
                // Slides only when the bar comes or goes, not when the count changes.
                contentKey = { it != null },
                transitionSpec = {
                    (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
                },
                contentAlignment = Alignment.BottomCenter,
                label = "selection",
            ) { selection ->
                if (selection == null) {
                    Spacer(Modifier.fillMaxWidth())
                } else {
                    SelectionBar(
                        selection = selection,
                        enabled = state.run == null && targets.isNotEmpty(),
                        onClear = viewModel::clearSelection,
                        onAction = { confirming = it },
                    )
                }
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
            if (fixedHeader) header()
            // The list scrolls behind the navigation bar.
            Box(Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    Modifier.fillMaxSize().fadingTop(),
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
                        AppRow(
                            app = app,
                            selected = app.packageName in state.selected,
                            detail = state.stats[app.packageName]?.let { detail(it, state.sort) },
                            explainJunk = state.tab == AppTab.JUNK,
                        ) {
                            leaveSearch()
                            viewModel.toggleApp(app.packageName)
                        }
                    }
                }
                // Drawn over the gap above the first row, so nothing moves.
                if (state.refreshing) {
                    val refreshing = stringResource(R.string.list_refreshing)
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = refreshing },
                    )
                }
            }
        }
    }

    val mode = confirming
    if (mode != null && targets.isNotEmpty() && state.run == null) {
        ConfirmDialog(
            targets = targets,
            mode = mode,
            onConfirm = {
                confirming = null
                viewModel.startRun(mode)
            },
            onDismiss = { confirming = null },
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
    onSort: (AppSort) -> Unit,
    menu: @Composable () -> Unit,
    onLeaveSearch: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchBar(
            state = state,
            query = query,
            onQuery = onQuery,
            onTab = onTab,
            onSort = onSort,
            menu = menu,
            onLeave = onLeaveSearch,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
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
            modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = description },
        )
    }
}

@Composable
private fun SearchBar(
    state: UiState,
    query: String,
    onQuery: (String) -> Unit,
    onTab: (AppTab) -> Unit,
    onSort: (AppSort) -> Unit,
    menu: @Composable () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(state.apps) { AppTab.entries.associateWith { state.apps.count(it::contains) } }
    // The hint doubles as the label of the current filter.
    val hint = stringResource(state.tab.title())
    val searchLabel = stringResource(R.string.list_search, hint)
    Surface(modifier.fillMaxWidth(), shape = CircleShape, color = colors.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .semantics { contentDescription = searchLabel },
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
            FilterMenu(state, counts, onTab, onSort, onLeave)
            menu()
        }
    }
}

@Composable
private fun FilterMenu(
    state: UiState,
    counts: Map<AppTab, Int>,
    onTab: (AppTab) -> Unit,
    onSort: (AppSort) -> Unit,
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
                    text = { Text(stringResource(R.string.list_tab_count, stringResource(tab.title()), counts.getValue(tab))) },
                    leadingIcon = { RadioButton(selected = state.tab == tab, onClick = null) },
                    onClick = {
                        open = false
                        onTab(tab)
                    },
                    modifier = Modifier.semantics { selected = state.tab == tab },
                )
            }
            HorizontalDivider()
            AppSort.entries.forEach { sort ->
                DropdownMenuItem(
                    text = { Text(stringResource(sort.title())) },
                    leadingIcon = { RadioButton(selected = state.sort == sort, onClick = null) },
                    onClick = {
                        open = false
                        onSort(sort)
                    },
                    modifier = Modifier.semantics { selected = state.sort == sort },
                )
            }
        }
    }
}

@Composable
private fun MoreMenu(
    canRefresh: Boolean,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    onHistory: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = {
                onOpen()
                open = true
            },
        ) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.list_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun Entry(@StringRes title: Int, enabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(title)) },
                enabled = enabled,
                onClick = {
                    open = false
                    action()
                },
            )
            Entry(R.string.list_refresh, enabled = canRefresh, action = onRefresh)
            Entry(R.string.history_title, action = onHistory)
            Entry(R.string.backup_export, action = onExport)
            Entry(R.string.backup_import, action = onImport)
        }
    }
}

@StringRes
private fun AppSort.title(): Int = when (this) {
    AppSort.NAME -> R.string.sort_name
    AppSort.SIZE -> R.string.sort_size
    AppSort.LAST_USED -> R.string.sort_last_used
}

/** The value the list is sorted by; the size when sorted by name. */
@Composable
private fun detail(stats: AppStats, sort: AppSort): String = when {
    sort != AppSort.LAST_USED -> Formatter.formatShortFileSize(LocalContext.current, stats.sizeBytes)
    stats.lastUsed == 0L -> stringResource(R.string.list_never_used)
    else -> DateUtils.getRelativeTimeSpanString(
        stats.lastUsed, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS,
    ).toString()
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
private fun AppRow(
    app: AppEntry,
    selected: Boolean,
    detail: String?,
    explainJunk: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = stringResource(R.string.list_copy_package),
                onLongClick = { copyPackageName(context, app.packageName) },
                onClick = onToggle,
            )
            .semantics { toggleableState = ToggleableState(selected) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        // The icon and the checkbox stay level with the name, whatever follows below.
        Row(
            modifier = Modifier.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(app)
            Column(Modifier.weight(1f)) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (detail != null) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Checkbox(checked = selected, onCheckedChange = null)
        }
        val junk = app.junk?.takeIf { explainJunk }
        if (junk != null || app.isCritical || app.status != AppStatus.ENABLED) {
            // Same left and right edge as the name: past the icon, up to the checkbox.
            Column(Modifier.padding(start = 52.dp, end = 36.dp)) {
                if (junk != null) {
                    Text(
                        stringResource(junk.description),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                FlowRow(
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when {
                        junk == null -> Unit
                        junk.losesFeature ->
                            Tag(R.string.junk_consider, colors.tertiaryContainer, colors.onTertiaryContainer)
                        else -> Tag(R.string.junk_safe, colors.secondaryContainer, colors.onSecondaryContainer)
                    }
                    if (app.isCritical) {
                        Tag(R.string.list_critical, colors.errorContainer, colors.onErrorContainer)
                    }
                    when (app.status) {
                        AppStatus.REMOVED ->
                            Tag(R.string.list_status_removed, colors.surfaceVariant, colors.onSurfaceVariant)
                        AppStatus.DISABLED ->
                            Tag(R.string.list_status_disabled, colors.surfaceVariant, colors.onSurfaceVariant)
                        AppStatus.ENABLED -> Unit
                    }
                }
            }
        }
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
    ) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

private data class Selection(val count: Int, val hidden: Int, val restoring: Boolean)

/** Floats above the list, shaped like the search bar. */
@Composable
private fun SelectionBar(
    selection: Selection,
    enabled: Boolean,
    onClear: () -> Unit,
    onAction: (RunMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val labels = if (selection.restoring) {
        listOf(R.string.action_restore)
    } else {
        listOf(R.string.action_disable, R.string.action_remove)
    }
    val hidden = if (selection.hidden > 0) stringResource(R.string.list_hidden, selection.hidden) else ""
    val measurer = rememberTextMeasurer()
    val textWidth = labels.sumOf { measurer.measure(stringResource(it), MaterialTheme.typography.labelLarge).size.width } +
        measurer.measure(hidden, MaterialTheme.typography.labelSmall).size.width
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Long words or large text: the labels matter more than their icons.
        val icons = with(LocalDensity.current) { textWidth.toDp() } + 64.dp + 58.dp * labels.size <=
            minOf(maxWidth, 480.dp)
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainerHighest,
            shadowElevation = 3.dp,
            modifier = Modifier.widthIn(max = 480.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Clear, stringResource(R.string.list_clear_all))
                }
                val description = stringResource(R.string.list_selected, selection.count)
                Column(Modifier.weight(1f)) {
                    Text(
                        selection.count.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { contentDescription = description },
                    )
                    if (selection.hidden > 0) {
                        Text(
                            stringResource(R.string.list_hidden, selection.hidden),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selection.restoring) {
                    BarButton(
                        R.string.action_restore, rememberVectorPainter(Icons.Filled.Refresh).takeIf { icons }, enabled,
                        colors.primary, colors.onPrimary,
                    ) { onAction(RunMode.RESTORE) }
                } else {
                    BarButton(
                        R.string.action_disable, painterResource(R.drawable.ic_disable).takeIf { icons }, enabled,
                        Color.Transparent, colors.onSurface,
                    ) { onAction(RunMode.DISABLE) }
                    BarButton(
                        R.string.action_remove, rememberVectorPainter(Icons.Filled.Delete).takeIf { icons }, enabled,
                        colors.errorContainer, colors.onErrorContainer,
                    ) { onAction(RunMode.REMOVE) }
                }
            }
        }
    }
}

@Composable
private fun BarButton(
    @StringRes title: Int,
    icon: Painter?,
    enabled: Boolean,
    container: Color,
    content: Color,
    onClick: () -> Unit,
) = TextButton(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.textButtonColors(containerColor = container, contentColor = content),
    contentPadding = if (icon == null) PaddingValues(horizontal = 14.dp) else PaddingValues(start = 14.dp, end = 18.dp),
    modifier = Modifier.heightIn(min = 48.dp),
) {
    if (icon != null) Icon(icon, contentDescription = null, Modifier.padding(end = 6.dp).size(20.dp))
    Text(stringResource(title), maxLines = 1)
}
