package com.usesecuro.feature.connections.repositoryapi

enum class ConnectionStatus {
    ACTIVE,
    ERROR,
    EXPIRED,

    /** A status a newer server added. */
    OTHER,
    ;

    /** Securo offers to reconnect any connection that isn't active. */
    val needsReconnect: Boolean get() = this != ACTIVE

    companion object {
        fun fromServer(value: String): ConnectionStatus = when (value) {
            "active" -> ACTIVE
            "error" -> ERROR
            "expired" -> EXPIRED
            else -> OTHER
        }
    }
}

data class BankConnection(
    val id: String,
    /** Securo's provider id (`pluggy`, `enable_banking`, `simplefin`). */
    val provider: String,
    /** The user's name for it, else its one institution's name. */
    val name: String,
    /** More than one: a link that spans several banks (SimpleFIN), named after its provider instead. */
    val institutionCount: Int,
    val status: ConnectionStatus,
    /** Epoch millis of the last sync, `null` before the first. */
    val lastSyncAt: Long?,
)

/** How a provider connects a bank, as Securo's `flow_type` says. */
enum class ConnectFlow {
    /** The provider's own JavaScript window (Pluggy): it runs only inside Securo's web app. */
    WIDGET,

    /** The bank's consent page, which then returns to Securo's web app (Enable Banking). */
    OAUTH,

    /** A setup token the user gets from the provider and pastes (SimpleFIN). */
    TOKEN,

    UNKNOWN,
    ;

    companion object {
        fun fromServer(value: String?): ConnectFlow = when (value) {
            "widget" -> WIDGET
            "oauth" -> OAUTH
            "token" -> TOKEN
            else -> UNKNOWN
        }
    }
}

data class BankProvider(
    val name: String,
    val displayName: String,
    val flow: ConnectFlow,
    /** Whether this server has the provider's keys; one without them can't connect. */
    val configured: Boolean,
    /** Whether it can also bring investment holdings into Assets. */
    val supportsAssetSync: Boolean,
)

data class Institution(
    /** Securo's id for it, sent back as is. */
    val name: String,
    val displayName: String,
    val country: String,
    val maxConsentDays: Int?,
)

data class InstitutionList(val countries: List<String>, val institutions: List<Institution>)

data class SyncOutcome(
    val connection: BankConnection,
    /** Transactions the sync matched with ones already in Securo. */
    val mergedCount: Int,
    /** The provider throttled the request: nothing new was fetched. */
    val rateLimited: Boolean,
)

/** Where Securo takes an imported transaction's payee from (`payee_source`). */
enum class PayeeSource(val serverValue: String) {
    /** Securo picks the best field the provider sends. */
    AUTO("auto"),
    MERCHANT("merchant"),
    PAYMENT_DATA("payment_data"),
    DESCRIPTION("description"),

    /** Imported transactions get no payee. */
    NONE("none"),
    ;

    companion object {
        /** Securo's default, also for a value a newer server added. */
        fun fromServer(value: String?): PayeeSource = entries.firstOrNull { it.serverValue == value } ?: AUTO
    }
}

/** A connection's settings as Securo keeps them, with Securo's defaults for those never set. */
data class ConnectionSettings(
    val connection: BankConnection,
    /** The user's name for it; blank when it goes by its bank's name. */
    val displayName: String,
    /** The bank's name, what the connection is called without a name of its own. */
    val institutionName: String,
    val payeeSource: PayeeSource,
    /** Whether transactions the bank hasn't settled yet are imported. */
    val importPending: Boolean,
    /** Whether investment holdings are brought into Assets (only when [supportsAssetSync]). */
    val syncAssets: Boolean,
    /** The provider can bring investment holdings at all. */
    val supportsAssetSync: Boolean,
)

/**
 * What to change in a connection's settings; `null` leaves a setting as it is. A blank
 * [displayName] removes the name, so the connection goes by its bank's again.
 */
data class ConnectionSettingsChange(
    val displayName: String? = null,
    val payeeSource: PayeeSource? = null,
    val importPending: Boolean? = null,
    val syncAssets: Boolean? = null,
) {
    /** Changes how Securo imports the connection's transactions or holdings (not only its name). */
    val affectsImports: Boolean get() = payeeSource != null || importPending != null || syncAssets != null

    val isEmpty: Boolean get() = displayName == null && !affectsImports
}
