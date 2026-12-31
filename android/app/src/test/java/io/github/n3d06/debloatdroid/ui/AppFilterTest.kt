package io.github.n3d06.debloatdroid.ui

import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.AppStats
import io.github.n3d06.debloatdroid.core.AppStatus
import io.github.n3d06.debloatdroid.core.JunkInfo
import io.github.n3d06.debloatdroid.core.RunMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFilterTest {
    private fun app(name: String, label: String, system: Boolean = false, status: AppStatus = AppStatus.ENABLED) =
        AppEntry(name, label, system, status, isCritical = false)

    private val recorder = app("com.example.recorder", "Ghi âm")
    private val maps = app("com.example.maps", "Bản Đồ")
    private val dialer = app("com.oem.dialer", "Phone", system = true)
    private val bloat = app("com.oem.bloat", "Bloat", system = true, status = AppStatus.REMOVED)
    private val paused = app("com.example.paused", "Paused", status = AppStatus.DISABLED)
    private val all = listOf(recorder, maps, dialer, bloat, paused)

    @Test
    fun tabsSplitAppsByKindAndStatus() {
        assertEquals(listOf(recorder, maps), filterApps(all, AppTab.USER, ""))
        assertEquals(listOf(dialer), filterApps(all, AppTab.SYSTEM, "  "))
        assertEquals(listOf(bloat, paused), filterApps(all, AppTab.REMOVED, ""))
    }

    @Test
    fun junkTabShowsOnlyEnabledJunk() {
        val ads = app("com.oem.ads", "Ads", system = true).copy(junk = JunkInfo(0, losesFeature = false))
        val removedAds = ads.copy(packageName = "com.oem.ads2", status = AppStatus.REMOVED)
        val apps = all + ads + removedAds
        assertEquals(listOf(ads), filterApps(apps, AppTab.JUNK, ""))
        assertEquals(listOf(dialer, ads), filterApps(apps, AppTab.SYSTEM, ""))
        assertEquals(listOf(ads), actionTargets(apps, setOf(ads.packageName, removedAds.packageName), AppTab.JUNK))
    }

    @Test
    fun searchMatchesLabelWithoutAccentsAndPackageName() {
        assertEquals(listOf(recorder), filterApps(all, AppTab.USER, " GHI AM "))
        assertEquals(listOf(maps), filterApps(all, AppTab.USER, "ban do"))
        assertEquals(listOf(maps), filterApps(all, AppTab.USER, "bản đồ"))
        assertEquals(listOf(maps), filterApps(all, AppTab.USER, "example.MAPS"))
        assertTrue(filterApps(all, AppTab.USER, "dialer").isEmpty())
    }

    @Test
    fun removeCoversUserAndSystemButNeverRemovedApps() {
        val selected = setOf(recorder.packageName, dialer.packageName, bloat.packageName)
        assertEquals(listOf(recorder, dialer), actionTargets(all, selected, AppTab.USER))
        assertEquals(listOf(recorder, dialer), actionTargets(all, selected, AppTab.SYSTEM))
        assertEquals(listOf(bloat), actionTargets(all, selected, AppTab.REMOVED))
    }

    @Test
    fun sortsBySizeAndLongestUnused() {
        val stats = mapOf(
            recorder.packageName to AppStats(sizeBytes = 10, lastUsed = 0),
            maps.packageName to AppStats(sizeBytes = 99, lastUsed = 500),
        )
        val apps = listOf(dialer, maps, recorder)
        assertEquals(apps, sortApps(apps, AppSort.NAME, stats))
        assertEquals(listOf(maps, recorder, dialer), sortApps(apps, AppSort.SIZE, stats))
        assertEquals(listOf(recorder, maps, dialer), sortApps(apps, AppSort.LAST_USED, stats))
    }

    @Test
    fun toggleShownKeepsOtherSelections() {
        val shown = listOf(recorder, maps)
        val selected = toggleShown(setOf(dialer.packageName, maps.packageName), shown)
        assertEquals(setOf(dialer.packageName, maps.packageName, recorder.packageName), selected)
        assertEquals(setOf(dialer.packageName), toggleShown(selected, shown))
        assertFalse(allSelected(selected, emptyList()))
    }

    @Test
    fun runCountsResultsAndReportsWhatIsLeft() {
        val run = RunState(RunMode.REMOVE, targets = listOf(recorder, maps, dialer, paused))
            .record(ActionResult.Success)
            .record(ActionResult.Failure("refused"))
            .record(ActionResult.DisabledInstead)

        assertEquals(1, run.succeeded)
        assertEquals(listOf(recorder, dialer), run.changed)
        assertEquals(1, run.disabledInstead)
        assertEquals(listOf(RunFailure(maps, "refused")), run.failures)
        assertEquals(paused, run.current)
        assertEquals(listOf(paused), run.unprocessed)
        assertNull(run.copy(finished = true).current)
    }
}
