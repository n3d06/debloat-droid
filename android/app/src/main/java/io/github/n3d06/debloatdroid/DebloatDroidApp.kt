package io.github.n3d06.debloatdroid

import android.app.Application
import io.github.n3d06.debloatdroid.adb.WirelessAdbClient
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.PackageRepository
import io.github.n3d06.debloatdroid.data.HistoryStore
import io.github.n3d06.debloatdroid.packages.AdbPackageRepository
import io.github.n3d06.debloatdroid.packages.AppStatsReader
import java.io.File

/** Holds the process-wide singletons. */
class DebloatDroidApp : Application() {
    val adb: AdbClient by lazy { WirelessAdbClient(this) }
    val packages: PackageRepository by lazy { AdbPackageRepository(this, adb) }
    val appStats by lazy { AppStatsReader(this, adb) }
    val history by lazy { HistoryStore(File(filesDir, "history.json")) }
}
