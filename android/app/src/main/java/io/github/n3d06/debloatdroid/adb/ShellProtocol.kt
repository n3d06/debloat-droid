package io.github.n3d06.debloatdroid.adb

import io.github.n3d06.debloatdroid.core.ShellResult

/**
 * Wraps [command] so its output ends with a "token:exitCode" line. The inner sh keeps a syntax error
 * or an `exit` in the command from skipping that line.
 */
internal fun wrapShellCommand(command: String, token: String): String {
    val quoted = "'" + command.replace("'", "'\\''") + "'"
    return "sh -c $quoted </dev/null 2>&1; r=\$?; echo; echo $token:\$r"
}

/** Returns null while [raw] does not yet end with the marker line of [wrapShellCommand]. */
internal fun parseShellOutput(raw: String, token: String): ShellResult? {
    val text = raw.replace("\r\n", "\n")
    val start = text.lastIndexOf("\n$token:")
    if (start < 0 || !text.endsWith("\n")) return null
    val code = text.substring(start + token.length + 2, text.length - 1)
    if (code.isEmpty() || code.any { it !in '0'..'9' }) return null
    return ShellResult(code.toIntOrNull() ?: return null, text.substring(0, start))
}
