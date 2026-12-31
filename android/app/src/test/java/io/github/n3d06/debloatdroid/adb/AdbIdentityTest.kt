package io.github.n3d06.debloatdroid.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdbIdentityTest {
    @Test fun survivesARoundTripAndIsSelfSigned() {
        val identity = AdbIdentity.generate()
        val copy = AdbIdentity.decode(identity.encode())
        assertEquals(identity.privateKey, copy.privateKey)
        assertEquals(identity.certificate, copy.certificate)
        copy.certificate.verify(copy.certificate.publicKey)
        copy.certificate.checkValidity()
    }

    @Test fun rejectsCorruptData() {
        val bytes = AdbIdentity.generate().encode()
        assertThrows(Exception::class.java) { AdbIdentity.decode(ByteArray(0)) }
        assertThrows(Exception::class.java) { AdbIdentity.decode(bytes.copyOf(bytes.size / 2)) }
        assertThrows(Exception::class.java) { AdbIdentity.decode(ByteArray(bytes.size)) }
    }
}
