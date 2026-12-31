package io.github.n3d06.debloatdroid.adb

import android.util.AtomicFile
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * The key adbd remembers after pairing. BouncyCastle only builds the certificate; every JCA lookup
 * leaves the provider out, so Android's own "BC" provider is neither used by name nor replaced.
 */
internal class AdbIdentity(val privateKey: PrivateKey, val certificate: X509Certificate) {

    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            for (part in listOf(privateKey.encoded, certificate.encoded)) {
                out.writeInt(part.size)
                out.write(part)
            }
        }
        return bytes.toByteArray()
    }

    companion object {
        /** Loads the stored identity, or replaces it with a new one when missing or corrupt. */
        fun loadOrCreate(file: File): AdbIdentity {
            val atomic = AtomicFile(file)
            runCatching { decode(atomic.readFully()) }.onSuccess { return it }
            return generate().also { identity ->
                val out = atomic.startWrite()
                try {
                    out.write(identity.encode())
                    atomic.finishWrite(out)
                } catch (e: IOException) {
                    atomic.failWrite(out)
                    throw e
                }
            }
        }

        fun decode(bytes: ByteArray): AdbIdentity {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            fun part(): ByteArray {
                val size = input.readInt()
                require(size in 1..input.available()) { "Corrupt identity" }
                return ByteArray(size).also(input::readFully)
            }
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(part()))
            val certificate = parseCertificate(part())
            require((key as RSAPrivateKey).modulus == (certificate.publicKey as RSAPublicKey).modulus) {
                "Key and certificate do not match"
            }
            return AdbIdentity(key, certificate)
        }

        fun generate(): AdbIdentity {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=Debloat Droid")
            val now = System.currentTimeMillis()
            val holder = X509v3CertificateBuilder(
                name,
                BigInteger.valueOf(now),
                Date(now - TimeUnit.DAYS.toMillis(1)),
                Date(now + TimeUnit.DAYS.toMillis(365L * 30)),
                name,
                SubjectPublicKeyInfo.getInstance(pair.public.encoded),
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            return AdbIdentity(pair.private, parseCertificate(holder.encoded))
        }

        private fun parseCertificate(der: ByteArray) = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    }
}
