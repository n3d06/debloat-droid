package io.github.n3d06.debloatdroid.packages

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.os.storage.StorageManager
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.AppStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Sizes and last use, which need Android's "usage access". */
class AppStatsReader(context: Context, private val adb: AdbClient) {
    private val context = context.applicationContext

    @Suppress("DEPRECATION") // The replacement needs a newer Android.
    fun hasAccess(): Boolean =
        context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
        ) == AppOpsManager.MODE_ALLOWED

    /** Call only after the user agreed. Returns false when the phone refuses. */
    suspend fun grantAccess(): Boolean {
        adb.shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        return hasAccess()
    }

    suspend fun read(packageNames: List<String>): Map<String, AppStats> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val usage = context.getSystemService(UsageStatsManager::class.java)
            .queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(730), now)
        val storage = context.getSystemService(StorageStatsManager::class.java)
        val user = Process.myUserHandle()
        buildMap {
            for (name in packageNames) {
                ensureActive()
                // Fails for packages that are not installed or that the ROM hides.
                val size = runCatching {
                    storage.queryStatsForPackage(StorageManager.UUID_DEFAULT, name, user).run { appBytes + dataBytes }
                }.getOrNull() ?: continue
                put(name, AppStats(size, usage[name]?.lastTimeUsed ?: 0))
            }
        }
    }
}
