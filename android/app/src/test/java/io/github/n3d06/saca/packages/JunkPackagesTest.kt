package io.github.n3d06.saca.packages

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JunkPackagesTest {
    @Test
    fun matchesKnownNamesAndInstallerPrefixes() {
        assertTrue(isKnownJunk("com.miui.analytics"))
        assertTrue(isKnownJunk("com.aura.oobe.samsung"))
    }

    @Test
    fun leavesAppsPeopleUseAlone() {
        listOf("com.facebook.katana", "com.miui.home", "com.zing.zalo", "com.android.systemui")
            .forEach { assertFalse(it, isKnownJunk(it)) }
    }
}
