package io.github.n3d06.saca.packages

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.webkit.WebView
import io.github.n3d06.saca.core.ActionResult
import io.github.n3d06.saca.core.AdbClient
import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.PackageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * Package states come from pm over ADB, because some Chinese ROMs hide apps from PackageManager
 * behind an extra permission. PackageManager only supplies the labels.
 */
class AdbPackageRepository(context: Context, adb: AdbClient) : PackageRepository {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val commands = PackageCommands(adb, appContext.packageName)

    override suspend fun list(): List<AppEntry> = withContext(Dispatchers.IO) {
        val states = commands.states()
        val labels = loadLabels()
        val inUse = packagesInUse()
        states
            .map {
                val critical = isKnownCritical(it.name) || it.name in inUse
                AppEntry(
                    packageName = it.name,
                    label = labels[it.name] ?: it.name,
                    isSystem = it.isSystem,
                    status = it.status,
                    isCritical = critical,
                    isJunk = !critical && isKnownJunk(it.name),
                )
            }
            .sortedWith(compareBy(Collator.getInstance()) { it.label })
    }

    override suspend fun remove(packageName: String): ActionResult = commands.remove(packageName)

    override suspend fun restore(packageName: String): ActionResult = commands.restore(packageName)

    private fun loadLabels(): Map<String, String> {
        val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS
        return packageManager.getInstalledApplications(flags).associate {
            it.packageName to it.loadLabel(packageManager).toString().trim().ifEmpty { it.packageName }
        }
    }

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
