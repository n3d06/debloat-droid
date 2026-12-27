package io.github.n3d06.saca

import android.app.Application
import io.github.n3d06.saca.adb.WirelessAdbClient
import io.github.n3d06.saca.core.AdbClient
import io.github.n3d06.saca.core.PackageRepository
import io.github.n3d06.saca.data.HistoryStore
import io.github.n3d06.saca.packages.AdbPackageRepository
import io.github.n3d06.saca.packages.AppStatsReader
import java.io.File

/** Holds the process-wide singletons. */
class SacaApp : Application() {
    val adb: AdbClient by lazy { WirelessAdbClient(this) }
    val packages: PackageRepository by lazy { AdbPackageRepository(this, adb) }
    val appStats by lazy { AppStatsReader(this, adb) }
    val history by lazy { HistoryStore(File(filesDir, "history.json")) }
}
