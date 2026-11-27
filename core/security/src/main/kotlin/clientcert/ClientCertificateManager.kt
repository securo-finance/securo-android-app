package com.usesecuro.core.security.clientcert

import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.atomic.AtomicReference
import android.content.Context
import android.content.SharedPreferences
import android.security.KeyChain
import android.security.KeyChainException
import androidx.core.content.edit
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.model.ClientCertificate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.X509KeyManager

sealed interface ClientCertificateImportResult {
    data class Success(val certificate: ClientCertificate) : ClientCertificateImportResult

    /** Not a PKCS#12 file, or the password is wrong. */
    data object InvalidFileOrPassword : ClientCertificateImportResult

    /** The file holds certificates but no private key. */
    data object NoPrivateKey : ClientCertificateImportResult
}

/**
 * TLS client certificates for servers behind a reverse proxy that requires mutual TLS, modelled on
 * the Immich app's `HttpClientManager`:
 * - a certificate chosen from Android's credential storage (KeyChain): only its alias is kept;
 * - or a PKCS#12 file imported into the Android Keystore, where the private key is non-exportable.
 *
 * [keyManager] resolves the certificate at handshake time, so changes apply to new connections
 * without rebuilding HTTP clients. Listeners are told when to drop pooled connections.
 */
@Singleton
class ClientCertificateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    // Loaded on first use: both read from disk or the Keystore, and Hilt builds this on the main
    // thread. The first use is the initial load below (IO) or a handshake (a network thread).
    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val keyStore: KeyStore by lazy { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) } }
    private val changeListeners = CopyOnWriteArrayList<() -> Unit>()

    private val keyChainAliasRef by lazy { AtomicReference(prefs.getString(PREF_KEYCHAIN_ALIAS, null)) }
    private var keyChainAlias: String?
        get() = keyChainAliasRef.get()
        set(value) = keyChainAliasRef.set(value)

    /** `null` until the stored certificate has been read, off the main thread. */
    private val _certificate = MutableStateFlow<ClientCertificate?>(null)
    val certificate: StateFlow<ClientCertificate?> = _certificate.asStateFlow()

    private val initialLoad: Job = CoroutineScope(SupervisorJob() + ioDispatcher).launch { _certificate.value = currentCertificate() }

    val keyManager: X509KeyManager = DynamicKeyManager()

    fun addChangeListener(listener: () -> Unit) {
        changeListeners += listener
    }

    /** Uses an alias the user picked in `KeyChain.choosePrivateKeyAlias`. */
    suspend fun useSystemCertificate(alias: String): ClientCertificate? = withContext(ioDispatcher) {
        // Reading the chain also confirms the app was granted access to this alias.
        val leaf = try {
            KeyChain.getCertificateChain(context, alias)?.firstOrNull()
        } catch (_: KeyChainException) {
            null
        } ?: return@withContext null
        synchronized(this@ClientCertificateManager) {
            deleteImportedKey()
            keyChainAlias = alias
            prefs.edit { putString(PREF_KEYCHAIN_ALIAS, alias) }
        }
        changed()
        ClientCertificate(leaf.subjectX500Principal.name, ClientCertificate.Source.SYSTEM)
    }

    /** Imports a `.p12`/`.pfx` file. The password is only used to open it and is not kept. */
    suspend fun importPkcs12(file: ByteArray, password: CharArray): ClientCertificateImportResult =
        withContext(ioDispatcher) {
            val entry = try {
                readPkcs12(file, password)
            } catch (_: Pkcs12Exception.NoPrivateKey) {
                return@withContext ClientCertificateImportResult.NoPrivateKey
            } catch (_: Pkcs12Exception.Invalid) {
                return@withContext ClientCertificateImportResult.InvalidFileOrPassword
            } finally {
                password.fill('\u0000')
            }
            synchronized(this@ClientCertificateManager) {
                clearKeyChainAlias()
                deleteImportedKey()
                keyStore.setKeyEntry(IMPORTED_ALIAS, entry.privateKey, null, entry.chain.toTypedArray())
            }
            changed()
            ClientCertificateImportResult.Success(
                ClientCertificate(entry.chain.first().subjectX500Principal.name, ClientCertificate.Source.IMPORTED),
            )
        }

    suspend fun remove() = withContext(ioDispatcher) {
        synchronized(this@ClientCertificateManager) {
            clearKeyChainAlias()
            deleteImportedKey()
        }
        changed()
    }

    private fun changed() {
        // A change wins over a slower first read, which would otherwise publish the old certificate.
        initialLoad.cancel()
        _certificate.value = currentCertificate()
        changeListeners.forEach { it() }
    }

    private fun currentCertificate(): ClientCertificate? {
        keyChainAlias?.let { alias ->
            // The subject needs a blocking KeyChain call; the alias is enough to show at startup.
            return ClientCertificate(alias, ClientCertificate.Source.SYSTEM)
        }
        val leaf = keyStore.getCertificate(IMPORTED_ALIAS) as? X509Certificate ?: return null
        return ClientCertificate(leaf.subjectX500Principal.name, ClientCertificate.Source.IMPORTED)
    }

    private fun clearKeyChainAlias() {
        keyChainAlias = null
        prefs.edit { remove(PREF_KEYCHAIN_ALIAS) }
    }

    private fun deleteImportedKey() {
        if (keyStore.containsAlias(IMPORTED_ALIAS)) keyStore.deleteEntry(IMPORTED_ALIAS)
    }

    /** Picks the certificate at handshake time: the KeyChain alias first, then the imported key. */
    private inner class DynamicKeyManager : X509KeyManager {
        override fun chooseClientAlias(keyTypes: Array<String>?, issuers: Array<Principal>?, socket: Socket?): String? =
            keyChainAlias ?: IMPORTED_ALIAS.takeIf { keyStore.containsAlias(it) }

        override fun getClientAliases(keyType: String?, issuers: Array<Principal>?): Array<String>? =
            chooseClientAlias(null, issuers, null)?.let { arrayOf(it) }

        override fun getCertificateChain(alias: String): Array<X509Certificate>? =
            if (alias == keyChainAlias) {
                runCatching { KeyChain.getCertificateChain(context, alias) }.getOrNull()
            } else {
                keyStore.getCertificateChain(alias)?.filterIsInstance<X509Certificate>()?.toTypedArray()
            }

        override fun getPrivateKey(alias: String): PrivateKey? =
            if (alias == keyChainAlias) {
                runCatching { KeyChain.getPrivateKey(context, alias) }.getOrNull()
            } else {
                keyStore.getKey(alias, null) as? PrivateKey
            }

        // The app is only ever a TLS client.
        override fun getServerAliases(keyType: String?, issuers: Array<Principal>?): Array<String>? = null

        override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?): String? = null
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val IMPORTED_ALIAS = "securo.client_cert"
        const val PREFS_NAME = "securo.client_cert"
        const val PREF_KEYCHAIN_ALIAS = "keychain_alias"
    }
}
