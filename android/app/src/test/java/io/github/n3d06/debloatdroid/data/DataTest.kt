package io.github.n3d06.debloatdroid.data

import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.AppStatus
import io.github.n3d06.debloatdroid.core.RunMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataTest {
    private val first = HistoryBatch(1, RunMode.REMOVE, listOf(HistoryApp("com.a", "Ứng dụng \"A\"")))
    private val second = HistoryBatch(2, RunMode.DISABLE, listOf(HistoryApp("com.b", "B")))

    @Test
    fun historySurvivesSavingAndBadFiles() {
        assertEquals(listOf(second, first), decodeHistory(encodeHistory(listOf(second, first))))
        assertTrue(decodeHistory("[{\"time\":1").isEmpty())
        assertTrue(decodeHistory("[{\"time\":1,\"mode\":\"NEW\",\"apps\":[]}]").isEmpty())
    }

    @Test
    fun growingBatchReplacesItself() {
        val grown = second.copy(apps = second.apps + HistoryApp("com.c", "C"))
        assertEquals(listOf(grown, first), listOf(first).with(second).with(grown))
    }

    @Test
    fun backupHoldsOnlyChangedApps() {
        fun app(name: String, status: AppStatus) = AppEntry(name, name, true, status, false)
        val text = encodeBackup(
            listOf(app("com.on", AppStatus.ENABLED), app("com.off", AppStatus.DISABLED), app("com.gone", AppStatus.REMOVED)),
        )
        assertEquals(setOf("com.off", "com.gone"), decodeBackup(text))
        // Files saved up to 0.6.0 carry the old name
        assertEquals(setOf("com.off", "com.gone"), decodeBackup(text.replace("debloat-droid-removed-apps", "saca-removed-apps")))
        assertNull(decodeBackup("{}"))
        assertNull(decodeBackup("not json"))
    }
}
