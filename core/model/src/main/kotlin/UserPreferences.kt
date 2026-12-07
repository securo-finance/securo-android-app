package com.usesecuro.core.model

/** Device-level choices from Settings. Not personal data: kept when the user signs out. */
data class UserPreferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Material You colors from the wallpaper; off by default so the brand stays recognizable. */
    val dynamicColor: Boolean = false,
    /** Privacy mode: amounts are masked everywhere (spec section 7). */
    val hideAmounts: Boolean = false,
    /**
     * Allows screen capture (screenshots, screen-share, recents preview). Off by default, so
     * `FLAG_SECURE` applies (spec section 8, PLATFORM-3, secure-by-default), as Preferences says.
     * Turning protection off (allowing capture) needs `confirmIdentity()`.
     */
    val allowScreenshots: Boolean = false,
    /** Transactions can have attachments (receipts, documents); on by default. */
    val attachmentsEnabled: Boolean = true,
    /** The largest file the app uploads, one of [ATTACHMENT_SIZE_CHOICES_MB]; Securo's own limit still applies. */
    val attachmentMaxSizeMb: Int = DEFAULT_ATTACHMENT_SIZE_MB,
    /** Assets show logos from the market data provider's URLs, which tells it what you hold. */
    val showTickerLogos: Boolean = true,
    /** Privacy: masks the server's domain in Preferences (for screenshots or screen-sharing). */
    val maskServer: Boolean = false,
    /** The main screens take the active workspace's color as their accent (buttons, the bar, switches). */
    val workspaceAccent: Boolean = true,
    /**
     * "Lock the Taxes & Fees category" (recommended, on): fees always go to "Taxes & Fees", which
     * can't be edited, hidden or deleted. Off, a fee's category can be picked and that category edited.
     */
    val lockFeeCategory: Boolean = true,
    /**
     * Times "Not now" was picked on the "Use fingerprint" offer after sign-in. From the third the
     * offer isn't shown again; turning "Use fingerprint" on resets it. Kept across sign-outs.
     */
    val fingerprintOfferSkips: Int = 0,
    /**
     * The active workspace's accent last seen (`#RRGGBB`, or empty for none), so the next start
     * shows it on the first screen instead of after the workspace loads. Cleared on sign-out.
     */
    val lastAccent: String? = null,
    /** The Reports screen's last ranges and intervals. The user's own: cleared on sign-out. */
    val reportSelection: SavedReportSelection = SavedReportSelection(),
    /**
     * Months of synced data kept on the device, one of [RETENTION_CHOICES_MONTHS] ([KEEP_FOREVER]
     * keeps everything). Back to the default on sign-out.
     */
    val cacheRetentionMonths: Int = DEFAULT_RETENTION_MONTHS,
    /** Notifications when a budget reaches 80% and 100% this month; off by default and on sign-out. */
    val budgetNotifications: Boolean = false,
    /** Which budget alerts were already posted this month. The user's own: cleared on sign-out. */
    val budgetAlertsSent: BudgetAlertsSent = BudgetAlertsSent(),
    /**
     * The transaction list already showed, once, that its rows can be swiped (a row peeks open and
     * springs back), or the person swiped a row on their own. A device tip: kept across sign-outs.
     */
    val swipeHintShown: Boolean = false,
    /**
     * The agent's proposals applied from this phone (their keys, latest last), so their cards show as
     * done when the conversation opens again. The user's own: cleared on sign-out.
     */
    val appliedAgentProposals: List<String> = emptyList(),
    /**
     * Home's optional cards turned off in "Personalize Home", by their stable keys. The order stays
     * the app's; only whether each shows is the person's. A device layout choice: kept across sign-outs.
     */
    val hiddenHomeCards: Set<String> = emptySet(),
)

/**
 * The budget alerts posted for [month] (`YYYY-MM-01`), as keys from the budgets feature. Another
 * month starts empty again.
 */
data class BudgetAlertsSent(val month: String? = null, val keys: Set<String> = emptySet())

/** "Keep data on this device": 6, 12 or 24 months, or forever. */
const val KEEP_FOREVER = 0
const val DEFAULT_RETENTION_MONTHS = 24
val RETENTION_CHOICES_MONTHS = listOf(6, 12, DEFAULT_RETENTION_MONTHS, KEEP_FOREVER)

/** What "Maximum file size" offers: Securo's default limit is 10 MB. */
val ATTACHMENT_SIZE_CHOICES_MB = listOf(1, 3, 5, 8, 10)
const val DEFAULT_ATTACHMENT_SIZE_MB = 10

enum class ThemeMode { SYSTEM, LIGHT, DARK }
