package io.github.n3d06.debloatdroid.ui

import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.AppStats
import io.github.n3d06.debloatdroid.core.AppStatus
import io.github.n3d06.debloatdroid.core.RunMode
import io.github.n3d06.debloatdroid.data.HistoryBatch
import java.text.Normalizer
import java.util.Locale

enum class AppTab {
    USER, JUNK, SYSTEM, REMOVED;

    val restores: Boolean get() = this == REMOVED
}

/** Junk apps are also listed under user or system apps. */
fun AppTab.contains(app: AppEntry): Boolean {
    val enabled = app.status == AppStatus.ENABLED
    return when (this) {
        AppTab.USER -> enabled && !app.isSystem
        AppTab.JUNK -> enabled && app.junk != null
        AppTab.SYSTEM -> enabled && app.isSystem
        AppTab.REMOVED -> !enabled
    }
}

private val combiningMarks = Regex("\\p{Mn}+")

/** Lower-cases and drops accents, so "ghi am" finds "Ghi âm". */
fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .lowercase(Locale.ROOT)
        .replace('đ', 'd')

fun filterApps(apps: List<AppEntry>, tab: AppTab, query: String): List<AppEntry> {
    val inTab = apps.filter(tab::contains)
    val needle = normalizeForSearch(query.trim())
    if (needle.isEmpty()) return inTab
    return inTab.filter {
        normalizeForSearch(it.label).contains(needle) || it.packageName.lowercase(Locale.ROOT).contains(needle)
    }
}

enum class AppSort { NAME, SIZE, LAST_USED }

/** Biggest first, or longest unused first. [apps] is already sorted by name. */
fun sortApps(apps: List<AppEntry>, sort: AppSort, stats: Map<String, AppStats>): List<AppEntry> = when (sort) {
    AppSort.NAME -> apps
    AppSort.SIZE -> apps.sortedByDescending { stats[it.packageName]?.sizeBytes ?: -1 }
    AppSort.LAST_USED -> apps.sortedBy { stats[it.packageName]?.lastUsed ?: Long.MAX_VALUE }
}

/** Selected apps the current tab's action applies to: remove covers every enabled app. */
fun actionTargets(apps: List<AppEntry>, selected: Set<String>, tab: AppTab): List<AppEntry> =
    apps.filter { it.packageName in selected && AppTab.REMOVED.contains(it) == tab.restores }

/** Apps of [batch] that can be brought back now. Removed user apps are gone from the phone. */
fun restorable(batch: HistoryBatch, apps: List<AppEntry>): List<AppEntry> {
    val names = batch.apps.mapTo(HashSet()) { it.packageName }
    return apps.filter { it.packageName in names && AppTab.REMOVED.contains(it) }
}

fun toggle(selected: Set<String>, packageName: String): Set<String> =
    if (packageName in selected) selected - packageName else selected + packageName

/** Selects every shown app, or clears them when all are already selected. */
fun toggleShown(selected: Set<String>, shown: List<AppEntry>): Set<String> {
    val names = shown.mapTo(HashSet()) { it.packageName }
    return if (allSelected(selected, shown)) selected - names else selected + names
}

fun allSelected(selected: Set<String>, shown: List<AppEntry>): Boolean =
    shown.isNotEmpty() && shown.all { it.packageName in selected }

data class RunFailure(val app: AppEntry, val message: String)

/** Progress, then the result, of one run. */
data class RunState(
    val mode: RunMode,
    val targets: List<AppEntry>,
    val succeeded: Int = 0,
    val disabledInstead: Int = 0,
    val failures: List<RunFailure> = emptyList(),
    /** Apps that were changed, for the history. */
    val changed: List<AppEntry> = emptyList(),
    val cancelRequested: Boolean = false,
    val connectionLost: Boolean = false,
    val finished: Boolean = false,
) {
    val processed: Int get() = succeeded + disabledInstead + failures.size
    val current: AppEntry? get() = if (finished) null else targets.getOrNull(processed)
    val unprocessed: List<AppEntry> get() = targets.drop(processed)

    fun record(result: ActionResult): RunState = when (result) {
        ActionResult.Success -> copy(succeeded = succeeded + 1, changed = changed + targets[processed])
        ActionResult.DisabledInstead -> copy(disabledInstead = disabledInstead + 1, changed = changed + targets[processed])
        is ActionResult.Failure -> copy(failures = failures + RunFailure(targets[processed], result.message))
    }
}
