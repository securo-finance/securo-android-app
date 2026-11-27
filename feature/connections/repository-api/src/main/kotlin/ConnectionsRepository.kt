package com.usesecuro.feature.connections.repositoryapi

import kotlinx.coroutines.flow.Flow

enum class ConnectionsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,

    /** The server sent more than the app accepts (`ResponseSizeLimit`). */
    TOO_LARGE,

    /** A viewer: Securo refuses every change to bank connections. */
    READ_ONLY,

    /** The connection is gone (deleted elsewhere), or the server has no such provider. */
    NOT_FOUND,

    /** Securo refused the request; the message says why when it gave one. */
    REJECTED,

    /** The bank or provider wants the user to sign in again (Securo's `credentials_invalid`). */
    NEEDS_RECONNECT,

    /** The bank consent was given, but no account was shared (Securo's `no_accounts_linked`). */
    NO_ACCOUNTS_SHARED,

    /** A SimpleFIN setup token works once; this one was already used (`setup_token_used`). */
    TOKEN_USED,

    /** The provider's session or consent ran out (410). */
    SESSION_EXPIRED,

    /** The provider isn't set up on this server any more (503). */
    NOT_CONFIGURED,
}

sealed interface ConnectionsResult<out T> {
    data class Success<T>(val value: T) : ConnectionsResult<T>

    data class Failure(val error: ConnectionsError, val message: String? = null) : ConnectionsResult<Nothing>
}

/**
 * Securo's bank connections (`/api/connections`), online only: the list, providers and banks are
 * read from the server each time and kept in memory. A connection's accounts and transactions
 * reach the device through the normal sync, which every change here requests.
 */
interface ConnectionsRepository {
    /** Each connection whose settings were saved here, as Securo answered, for an open list to show. */
    val settingsSaved: Flow<BankConnection>

    /** The workspace's connections. A connection not seen before (finished on the web) requests a sync. */
    suspend fun connections(): ConnectionsResult<List<BankConnection>>

    /** The providers Securo knows, with whether this server has them set up. */
    suspend fun providers(): ConnectionsResult<List<BankProvider>>

    /** Countries the provider covers, and its banks in [country] (none without one). */
    suspend fun institutions(provider: String, country: String?): ConnectionsResult<InstitutionList>

    /** The `https` address of the bank's consent page for a new connection to [institution]. */
    suspend fun consentUrl(provider: String, country: String, institution: Institution, syncAssets: Boolean?): ConnectionsResult<String>

    /** The `https` address where the bank renews an expired or failing connection's consent. */
    suspend fun renewalUrl(connectionId: String): ConnectionsResult<String>

    /**
     * Connects with a provider's setup token (SimpleFIN), or renews [reconnectId]'s with a new one.
     * The token is sent once and never kept. A sync follows.
     */
    suspend fun connectWithToken(provider: String, token: String, syncAssets: Boolean?, reconnectId: String?): ConnectionsResult<BankConnection>

    /** Asks the bank for fresh data now, then requests a sync so new transactions download. */
    suspend fun syncNow(connectionId: String): ConnectionsResult<SyncOutcome>

    /** [connectionId]'s current settings (from the list: Securo has no single-connection read). */
    suspend fun settings(connectionId: String): ConnectionsResult<ConnectionSettings>

    /**
     * Saves [change] (only what it names). A change to how transactions or holdings are imported
     * requests a sync, so what the next bank sync brings reaches the device.
     */
    suspend fun updateSettings(connectionId: String, change: ConnectionSettingsChange): ConnectionsResult<BankConnection>

    /** Removes the connection; Securo deletes its accounts and transactions. A sync follows. */
    suspend fun disconnect(connectionId: String): ConnectionsResult<Unit>

    /** The Accounts page of Securo's web app on the configured server, `null` without one. */
    suspend fun webAccountsUrl(): String?
}
