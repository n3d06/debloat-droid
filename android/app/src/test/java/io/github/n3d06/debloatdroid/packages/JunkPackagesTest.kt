package io.github.n3d06.debloatdroid.packages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JunkPackagesTest {
    @Test
    fun matchesKnownNamesAndInstallerPrefixes() {
        assertNotNull(junkInfo("com.miui.analytics"))
        assertEquals(junkInfo("com.samsung.preloadapp"), junkInfo("com.aura.oobe.samsung"))
        assertTrue(junkInfo("com.xiaomi.mipicks")!!.losesFeature)
    }

    @Test
    fun leavesAppsPeopleUseAlone() {
        listOf("com.facebook.katana", "com.miui.home", "com.zing.zalo", "com.android.systemui")
            .forEach { assertNull(it, junkInfo(it)) }
    }
}
