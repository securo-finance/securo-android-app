package com.usesecuro.core.security.clientcert

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

class Pkcs12Test {

    private val password = "s3cret".toCharArray()

    @Test
    fun readsKeyAndChain() {
        val entry = readPkcs12(pkcs12(withKey = true), password)

        assertEquals("CN=securo.test", entry.chain.single().subjectX500Principal.name)
    }

    @Test(expected = Pkcs12Exception.Invalid::class)
    fun wrongPasswordIsInvalid() {
        readPkcs12(pkcs12(withKey = true), "wrong".toCharArray())
    }

    @Test(expected = Pkcs12Exception.Invalid::class)
    fun garbageIsInvalid() {
        readPkcs12("not a certificate".toByteArray(), password)
    }

    @Test(expected = Pkcs12Exception.NoPrivateKey::class)
    fun certificateOnlyFileHasNoKey() {
        readPkcs12(pkcs12(withKey = false), password)
    }

    /** A PKCS#12 bundle like the ones users export from their proxy's CA. */
    private fun pkcs12(withKey: Boolean): ByteArray {
        val store = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        if (withKey) {
            val key = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair().private
            // The chain only has to parse; the key/certificate pairing is not checked by readPkcs12.
            store.setKeyEntry("client", key, password, arrayOf(TestCertificate))
        } else {
            store.setCertificateEntry("ca", TestCertificate)
        }
        return ByteArrayOutputStream().also { store.store(it, password) }.toByteArray()
    }

    private companion object {
        val TestCertificate: X509Certificate = CertificateFactory.getInstance("X.509").generateCertificate(
            Base64.getMimeDecoder().decode(
                """
                MIIBgTCCASegAwIBAgIUGjUNXDTln7ZuM9gqFtl7nvwb90wwCgYIKoZIzj0EAwIw
                FjEUMBIGA1UEAwwLc2VjdXJvLnRlc3QwHhcNMjYwOTI1MjI0ODM5WhcNMzYwOTIy
                MjI0ODM5WjAWMRQwEgYDVQQDDAtzZWN1cm8udGVzdDBZMBMGByqGSM49AgEGCCqG
                SM49AwEHA0IABBIUbKyInqv5iZjMslUzpl4ZvZg2n5ZfNthpxI+ub9TjhUK5PQUx
                GkNvgdlyEEr9oAWyt1GC/axnRasPWngqETGjUzBRMB0GA1UdDgQWBBQwFXL3zNFl
                wpeFuz/PGDmy2DJU5TAfBgNVHSMEGDAWgBQwFXL3zNFlwpeFuz/PGDmy2DJU5TAP
                BgNVHRMBAf8EBTADAQH/MAoGCCqGSM49BAMCA0gAMEUCIQDiRUYbIjkS16RVu+Gh
                rkM33KS5EW6Yn4NH6GrVoL6lTAIgEPhbEfpnfuJZbs4riMrQwKcJAFX9LvYM86qx
                QurqKMk=
                """.trimIndent(),
            ).inputStream(),
        ) as X509Certificate
    }
}
