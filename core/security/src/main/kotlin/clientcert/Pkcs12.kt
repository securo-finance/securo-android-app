package com.usesecuro.core.security.clientcert

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

internal class Pkcs12Entry(val privateKey: PrivateKey, val chain: List<X509Certificate>)

internal sealed class Pkcs12Exception(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Invalid(cause: Throwable) : Pkcs12Exception("Not a PKCS#12 file or wrong password", cause)
    class NoPrivateKey : Pkcs12Exception("The file contains no private key")
}

/** Reads the first key entry of a PKCS#12 file with the platform `KeyStore` implementation. */
internal fun readPkcs12(file: ByteArray, password: CharArray): Pkcs12Entry {
    val store = try {
        KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, password) } }
    } catch (exception: IOException) {
        throw Pkcs12Exception.Invalid(exception)
    } catch (exception: GeneralSecurityException) {
        throw Pkcs12Exception.Invalid(exception)
    }
    val alias = store.aliases().asSequence().firstOrNull(store::isKeyEntry) ?: throw Pkcs12Exception.NoPrivateKey()
    val key = try {
        store.getKey(alias, password) as? PrivateKey
    } catch (exception: GeneralSecurityException) {
        throw Pkcs12Exception.Invalid(exception)
    } ?: throw Pkcs12Exception.NoPrivateKey()
    val chain = store.getCertificateChain(alias)?.filterIsInstance<X509Certificate>().orEmpty()
    if (chain.isEmpty()) throw Pkcs12Exception.NoPrivateKey()
    return Pkcs12Entry(key, chain)
}
