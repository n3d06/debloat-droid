package io.github.n3d06.debloatdroid.packages

import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.AdbException
import io.github.n3d06.debloatdroid.core.AppStatus

internal data class PackageState(val name: String, val isSystem: Boolean, val status: AppStatus, val apkPath: String? = null)

/** The pm commands for user 0. Free of Android classes so it can be unit tested. */
internal class PackageCommands(private val adb: AdbClient, private val ownPackage: String) {

    suspend fun states(): List<PackageState> {
        val installed = listPackages()
        if (installed.isEmpty()) throw AdbException(AdbError.UNKNOWN, "pm returned no packages")
        val disabled = listPackages("-d")
        val system = listPackages("-s -u")
        val paths = parsePackagePaths(adb.shell("pm list packages -f -u --user 0").output)
        // Only system apps can be restored, so removed user apps are left out.
        return (installed + system).filter { it != ownPackage }.map { name ->
            val status = when (name) {
                !in installed -> AppStatus.REMOVED
                in disabled -> AppStatus.DISABLED
                else -> AppStatus.ENABLED
            }
            PackageState(name, name in system, status, paths[name])
        }
    }

    suspend fun remove(packageName: String): ActionResult {
        rejection(packageName)?.let { return it }
        val uninstall = adb.shell("pm uninstall --user 0 $packageName").output
        if (isUninstallSuccess(uninstall)) return ActionResult.Success

        if (packageName in listPackages("-s", packageName)) {
            val disable = adb.shell("pm disable-user --user 0 $packageName").output
            if (parseNewState(disable) == "disabled-user") return ActionResult.DisabledInstead
        }
        return ActionResult.Failure(failureMessage(uninstall))
    }

    suspend fun disable(packageName: String): ActionResult {
        rejection(packageName)?.let { return it }
        val output = adb.shell("pm disable-user --user 0 $packageName").output
        return if (parseNewState(output) == "disabled-user") {
            ActionResult.Success
        } else {
            ActionResult.Failure(failureMessage(output))
        }
    }

    suspend fun restore(packageName: String): ActionResult {
        rejection(packageName)?.let { return it }
        if (packageName !in listPackages(filter = packageName)) {
            val install = adb.shell("cmd package install-existing --user 0 $packageName").output
            // pm can print the success line even when a policy blocked the install, so check again.
            if (!isInstallExistingSuccess(install, packageName) ||
                packageName !in listPackages(filter = packageName)
            ) {
                return ActionResult.Failure(failureMessage(install))
            }
        }
        if (packageName in listPackages("-d", packageName)) {
            val enable = adb.shell("pm enable --user 0 $packageName").output
            if (parseNewState(enable) != "enabled") return ActionResult.Failure(failureMessage(enable))
        }
        return ActionResult.Success
    }

    private fun rejection(packageName: String): ActionResult.Failure? = when {
        !isValidPackageName(packageName) -> ActionResult.Failure("Invalid package name")
        packageName == ownPackage -> ActionResult.Failure("Debloat Droid cannot change itself")
        else -> null
    }

    /** [filter] is a substring match in pm, so callers must still look for the exact name. */
    private suspend fun listPackages(options: String = "", filter: String = ""): Set<String> {
        val command = listOf("pm list packages", options, "--user 0", filter)
            .filter(String::isNotEmpty)
            .joinToString(" ")
        return parsePackageList(adb.shell(command).output)
    }
}
