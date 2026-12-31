package io.github.n3d06.debloatdroid.adb

import io.github.n3d06.debloatdroid.core.ShellResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellProtocolTest {
    private val token = "done0123"

    @Test fun parsesOutputAndExitCode() {
        assertEquals(ShellResult(0, "Success\n"), parseShellOutput("Success\n\n$token:0\n", token))
        assertEquals(ShellResult(127, "no newline"), parseShellOutput("no newline\n$token:127\n", token))
        assertEquals(ShellResult(1, ""), parseShellOutput("\n$token:1\n", token))
    }

    @Test fun normalisesPtyLineEndings() {
        assertEquals(ShellResult(0, "a\nb\n"), parseShellOutput("a\r\nb\r\n\r\n$token:0\r\n", token))
    }

    @Test fun waitsForTheWholeMarker() {
        val full = "out\n$token:12\n"
        for (end in 0 until full.length) assertNull(parseShellOutput(full.substring(0, end), token))
    }

    @Test fun ignoresMarkersOfOtherCallsAndTheEchoedCommand() {
        assertNull(parseShellOutput("\nother:0\n", token))
        assertNull(parseShellOutput("sh -c x; echo $token:\$r\n", token))
        assertNull(parseShellOutput("\n$token:\$r\n", token))
        assertEquals(ShellResult(3, "\n$token:0"), parseShellOutput("\n$token:0\n$token:3\n", token))
    }

    @Test fun wrappedCommandsRunInARealShell() {
        assertEquals(ShellResult(0, "it's\n"), run("echo \"it's\""))
        assertEquals(ShellResult(7, "x"), run("printf x; exit 7"))
        assertEquals(ShellResult(0, "err\n"), run("echo err >&2"))
        assertEquals(ShellResult(0, ""), run("cat"))
        assertEquals(false, run("echo 'unterminated").ok)
    }

    private fun run(command: String): ShellResult {
        val process = ProcessBuilder("sh", "-c", wrapShellCommand(command, token)).start()
        return checkNotNull(parseShellOutput(process.inputStream.bufferedReader().readText(), token))
    }
}
