package io.github.n3d06.debloatdroid.packages

private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*")
private val NEW_STATE = Regex("new state: (\\S+)$")
private val GENERIC_PARTS =
    setOf("android", "app", "apps", "google", "sec", "samsung", "huawei", "xiaomi", "miui", "overlay", "resources")
private const val MAX_MESSAGE_LENGTH = 300

/** Only names matching this may be put into a shell command. */
internal fun isValidPackageName(name: String): Boolean = PACKAGE_NAME.matches(name)

private fun lines(output: String): List<String> = output.lines().map(String::trim)

internal fun parsePackageList(output: String): Set<String> =
    lines(output)
        .filter { it.startsWith("package:") }
        .map { it.removePrefix("package:") }
        .filterTo(mutableSetOf(), ::isValidPackageName)

/** Lines look like "package:/data/app/~~x==/com.a-y==/base.apk=com.a"; the path can contain "=". */
internal fun parsePackagePaths(output: String): Map<String, String> =
    lines(output)
        .filter { it.startsWith("package:/") }
        .associate { it.substringAfterLast('=') to it.removePrefix("package:").substringBeforeLast('=') }

/** A readable name for packages that declare none, e.g. "com.android.wallpaper_backup" -> "Wallpaper Backup". */
internal fun friendlyName(packageName: String): String {
    val parts = packageName.split('.')
    val last = parts.last()
    val part = if (parts.size > 1 && last in GENERIC_PARTS) parts[parts.size - 2] else last
    return part.split('_').filter(String::isNotEmpty)
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        .ifEmpty { packageName }
}

internal fun isUninstallSuccess(output: String): Boolean = "Success" in lines(output)

internal fun isInstallExistingSuccess(output: String, packageName: String): Boolean =
    "Package $packageName installed for user: 0" in lines(output)

/** The state reported by pm enable / pm disable-user, e.g. "disabled-user". */
internal fun parseNewState(output: String): String? =
    lines(output).firstNotNullOfOrNull { NEW_STATE.find(it)?.groupValues?.get(1) }

/** pm's own message without the Java stack trace. */
internal fun failureMessage(output: String): String =
    lines(output)
        .filter { it.isNotEmpty() && !it.startsWith("at ") }
        .joinToString("\n")
        .take(MAX_MESSAGE_LENGTH)
        .ifEmpty { "Unknown error" }
