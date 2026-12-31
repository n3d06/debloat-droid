package io.github.n3d06.debloatdroid.packages

import io.github.n3d06.debloatdroid.core.ActionResult
import io.github.n3d06.debloatdroid.core.AdbClient
import io.github.n3d06.debloatdroid.core.AdbError
import io.github.n3d06.debloatdroid.core.AdbException
import io.github.n3d06.debloatdroid.core.AdbState
import io.github.n3d06.debloatdroid.core.AppStatus
import io.github.n3d06.debloatdroid.core.ShellResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val OWN = "io.github.n3d06.debloatdroid"

/** Answers each expected command in order and fails on anything else. */
private class FakeAdb(vararg replies: Pair<String, String>) : AdbClient {
    private val remaining = ArrayDeque(replies.toList())
    override val state = MutableStateFlow(AdbState.CONNECTED)

    override suspend fun pair(code: String) = Unit
    override suspend fun isAlive() = true
    override suspend fun connect() = Unit
    override suspend fun disconnect() = Unit
    override suspend fun shell(command: String): ShellResult {
        val (expected, output) = remaining.removeFirstOrNull() ?: throw AssertionError("Unexpected: $command")
        assertEquals(expected, command)
        return ShellResult(0, output)
    }

    fun assertDone() = assertTrue("Not run: $remaining", remaining.isEmpty())
}

class PackageCommandsTest {
    private fun check(
        expected: ActionResult,
        vararg replies: Pair<String, String>,
        action: suspend PackageCommands.() -> ActionResult,
    ) = runTest {
        val adb = FakeAdb(*replies)
        assertEquals(expected, PackageCommands(adb, OWN).action())
        adb.assertDone()
    }

    @Test
    fun listsStates() = runTest {
        val adb = FakeAdb(
            "pm list packages --user 0" to "package:com.user\npackage:com.sys\npackage:com.off\npackage:$OWN",
            "pm list packages -d --user 0" to "package:com.off",
            "pm list packages -s -u --user 0" to "package:com.sys\npackage:com.off\npackage:com.gone",
            "pm list packages -f -u --user 0" to "package:/system/app/Sys/Sys.apk=com.sys",
        )
        assertEquals(
            setOf(
                PackageState("com.user", false, AppStatus.ENABLED),
                PackageState("com.sys", true, AppStatus.ENABLED, "/system/app/Sys/Sys.apk"),
                PackageState("com.off", true, AppStatus.DISABLED),
                PackageState("com.gone", true, AppStatus.REMOVED),
            ),
            PackageCommands(adb, OWN).states().toSet(),
        )
    }

    @Test
    fun emptyListIsAnError() = runTest {
        try {
            PackageCommands(FakeAdb("pm list packages --user 0" to "Error"), OWN).states()
        } catch (e: AdbException) {
            assertEquals(AdbError.UNKNOWN, e.error)
            return@runTest
        }
        fail("Expected AdbException")
    }

    @Test
    fun rejectsBadNamesAndItselfWithoutRunningAnything() {
        check(ActionResult.Failure("Invalid package name")) { remove("com.a; reboot") }
        check(ActionResult.Failure("Invalid package name")) { restore("--user") }
        check(ActionResult.Failure("Debloat Droid cannot change itself")) { remove(OWN) }
    }

    @Test
    fun removes() = check(
        ActionResult.Success,
        "pm uninstall --user 0 com.a" to "Success\n",
    ) { remove("com.a") }

    @Test
    fun disablesSystemAppWhenUninstallIsRefused() = check(
        ActionResult.DisabledInstead,
        "pm uninstall --user 0 com.a" to "Failure [DELETE_FAILED_INTERNAL_ERROR]",
        "pm list packages -s --user 0 com.a" to "package:com.a",
        "pm disable-user --user 0 com.a" to "Package com.a new state: disabled-user",
    ) { remove("com.a") }

    @Test
    fun reportsPmMessageWhenDisableIsRefusedToo() = check(
        ActionResult.Failure("Failure [X]"),
        "pm uninstall --user 0 com.a" to "Failure [X]\n",
        "pm list packages -s --user 0 com.a" to "package:com.a",
        "pm disable-user --user 0 com.a" to "Package com.a new state: enabled",
    ) { remove("com.a") }

    @Test
    fun neverDisablesUserApp() = check(
        ActionResult.Failure("Failure [X]"),
        "pm uninstall --user 0 com.a" to "Failure [X]",
        "pm list packages -s --user 0 com.a" to "package:com.a.other",
    ) { remove("com.a") }

    @Test
    fun enablesDisabledApp() = check(
        ActionResult.Success,
        "pm list packages --user 0 com.a" to "package:com.a",
        "pm list packages -d --user 0 com.a" to "package:com.a",
        "pm enable --user 0 com.a" to "Package com.a new state: enabled",
    ) { restore("com.a") }

    @Test
    fun reinstallsAndEnables() = check(
        ActionResult.Success,
        "pm list packages --user 0 com.a" to "",
        "cmd package install-existing --user 0 com.a" to "Package com.a installed for user: 0",
        "pm list packages --user 0 com.a" to "package:com.a",
        "pm list packages -d --user 0 com.a" to "package:com.a",
        "pm enable --user 0 com.a" to "Package com.a new state: enabled",
    ) { restore("com.a") }

    @Test
    fun reportsFailedReinstall() = check(
        ActionResult.Failure("NameNotFoundException: Package com.a doesn't exist"),
        "pm list packages --user 0 com.a" to "",
        "cmd package install-existing --user 0 com.a" to "NameNotFoundException: Package com.a doesn't exist",
    ) { restore("com.a") }

    @Test
    fun disableKeepsTheApp() = check(
        ActionResult.Success,
        "pm disable-user --user 0 com.a" to "Package com.a new state: disabled-user",
    ) { disable("com.a") }

    @Test
    fun disableReportsRefusal() = check(
        ActionResult.Failure("Error: not allowed"),
        "pm disable-user --user 0 com.a" to "Error: not allowed",
    ) { disable("com.a") }
}
