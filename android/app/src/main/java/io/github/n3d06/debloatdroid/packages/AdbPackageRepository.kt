package io.github.n3d06.debloatdroid.packages

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.webkit.WebView
import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.AppEntry
import io.github.n3d06.debloatdroid.core.PackageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Package states come from pm over ADB, because some Chinese ROMs hide apps from PackageManager
 * behind an extra permission. Labels come from PackageManager, or else from the APK itself.
 */
class AdbPackageRepository(context: Context, adb: AdbClient) : PackageRepository {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val commands = PackageCommands(adb, appContext.packageName)

    override suspend fun list(): List<AppEntry> = withContext(Dispatchers.IO) {
        val states = commands.states()
        val visible = visibleLabels()
        val inUse = packagesInUse()
        states
            .map {
                val critical = isKnownCritical(it.name) || it.name in inUse
                AppEntry(
                    packageName = it.name,
                    label = visible[it.name] ?: archiveLabel(it.name, it.apkPath) ?: friendlyName(it.name),
                    isSystem = it.isSystem,
                    status = it.status,
                    isCritical = critical,
                    junk = if (critical) null else junkInfo(it.name),
                    apkPath = it.apkPath,
                )
            }
            .sortedWith(compareBy(Collator.getInstance()) { it.label })
    }

    override suspend fun remove(packageName: String): ActionResult = commands.remove(packageName)

    override suspend fun disable(packageName: String): ActionResult = commands.disable(packageName)

    override suspend fun restore(packageName: String): ActionResult = commands.restore(packageName)

    /** Labels of the apps PackageManager shows us. */
    private fun visibleLabels(): Map<String, String> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherLabels = packageManager.queryIntentActivities(launcher, 0)
            .associate { it.activityInfo.packageName to it }
        val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS
        return packageManager.getInstalledApplications(flags).associate { info ->
            info.packageName to cached(info.packageName, info.sourceDir) {
                info.realLabel() ?: launcherLabels[info.packageName]?.loadLabel(packageManager)?.toString()
                    ?.takeIf { it.isNotBlank() && it != info.packageName } ?: friendlyName(info.packageName)
            }
        }
    }

    /** APK files are world-readable even when the ROM hides the app. */
    private fun archiveLabel(packageName: String, path: String?): String? {
        if (path == null) return null
        return cached(packageName, path) {
            runCatching {
                packageManager.getPackageArchiveInfo(path, 0)?.applicationInfo?.run {
                    sourceDir = path
                    publicSourceDir = path
                    realLabel()
                }
            }.getOrNull() ?: friendlyName(packageName)
        }
    }

    /** loadLabel falls back to the Application class or package name, which are no use as a label. */
    private fun ApplicationInfo.realLabel(): String? =
        loadLabel(packageManager).toString().trim().takeIf { it.isNotEmpty() && it != packageName && it != name }

    /** Reading a label opens the APK, so keep it until the app or the language changes. */
    private fun cached(packageName: String, path: String?, load: () -> String): String =
        labels.getOrPut("$packageName|$path|${Locale.getDefault()}", load)

    /** The current launcher, keyboard, dialer and WebView provider. */
    private fun packagesInUse(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return setOfNotNull(
            packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName,
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/'),
            appContext.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            // Throws on devices without WebView.
            runCatching { WebView.getCurrentWebViewPackage()?.packageName }.getOrNull(),
        )
    }
}
