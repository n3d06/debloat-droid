package io.github.n3d06.debloatdroid.packages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PmOutputTest {
    @Test
    fun validatesPackageNames() {
        listOf("android", "com.miui.home", "com.a_b.C1", "com.x__auto_generated_rro_product")
            .forEach { assertTrue(it, isValidPackageName(it)) }
        listOf("", " com.a", "com.a ", "com.a\n", "com..a", ".com", "com.", "-k", "com.a;reboot", "com.a b", "\$(id)", "com.a&b", "com.a/b")
            .forEach { assertFalse(it, isValidPackageName(it)) }
    }

    @Test
    fun parsesPackageListAndIgnoresNoise() {
        val output = "WARNING: linker\r\npackage:com.a\r\npackage:com.b\n\npackage:bad;name\n"
        assertEquals(setOf("com.a", "com.b"), parsePackageList(output))
    }

    @Test
    fun uninstallNeedsAnExactSuccessLine() {
        assertTrue(isUninstallSuccess("Success\r\n"))
        assertTrue(isUninstallSuccess("WARNING: linker\nSuccess\n"))
        assertFalse(isUninstallSuccess("Failure [com.success.app: not a Success]"))
        assertFalse(isUninstallSuccess(""))
    }

    @Test
    fun parsesInstallExisting() {
        assertTrue(isInstallExistingSuccess("Package com.a installed for user: 0\n", "com.a"))
        assertFalse(isInstallExistingSuccess("Package com.a installed for user: 10\n", "com.a"))
        assertFalse(
            isInstallExistingSuccess(
                "android.content.pm.PackageManager\$NameNotFoundException: Package com.a doesn't exist",
                "com.a",
            ),
        )
    }

    @Test
    fun parsesNewState() {
        assertEquals("disabled-user", parseNewState("Package com.a new state: disabled-user\n"))
        assertEquals("enabled", parseNewState("Package com.a new state: enabled\n"))
        assertNull(parseNewState("Error: java.lang.SecurityException"))
    }

    @Test
    fun failureMessageDropsStackTrace() {
        assertEquals("Failure [X]", failureMessage("\nFailure [X]\n"))
        assertEquals(
            "java.lang.SecurityException: no",
            failureMessage("java.lang.SecurityException: no\n\tat com.android.A.b(A.java:1)\n"),
        )
        assertEquals("Unknown error", failureMessage(" \n"))
    }

    @Test
    fun knowsCriticalPackages() {
        assertTrue(isKnownCritical("com.android.systemui"))
        assertTrue(isKnownCritical("com.android.providers.telephony"))
        assertFalse(isKnownCritical("com.facebook.katana"))
    }

    @Test
    fun packagePathsMayContainEqualsSigns() {
        val output = "package:/data/app/~~aB==/com.a.b-cD==/base.apk=com.a.b\npackage:/system/app/C/C.apk=com.c\n"
        assertEquals(
            mapOf("com.a.b" to "/data/app/~~aB==/com.a.b-cD==/base.apk", "com.c" to "/system/app/C/C.apk"),
            parsePackagePaths(output),
        )
    }

    @Test
    fun friendlyNameSkipsGenericEndings() {
        assertEquals("Wallpaper Backup", friendlyName("com.android.wallpaper_backup"))
        assertEquals("Zalo", friendlyName("com.zalo.app"))
        assertEquals("Android", friendlyName("android"))
    }
}
