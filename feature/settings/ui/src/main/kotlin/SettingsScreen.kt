package com.usesecuro.feature.settings.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.theme.contentSidePadding
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.usesecuro.core.ui.topbar.rememberCollapsingTopAppBarBehavior
import com.usesecuro.core.ui.topbar.SecuroMediumTopAppBar
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.ATTACHMENT_SIZE_CHOICES_MB
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.ui.progress.WorkingBar
import androidx.compose.ui.Alignment
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.security.biometric.BiometricPromptText
import com.usesecuro.core.security.biometric.BiometricResult
import com.usesecuro.core.security.biometric.IdentityCheckResult
import com.usesecuro.core.security.biometric.authenticate
import com.usesecuro.core.security.biometric.confirmIdentity
import com.usesecuro.core.ui.currency.CurrencyListScreen
import java.time.LocalDate
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import kotlinx.coroutines.launch
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess

@Composable
internal fun SettingsRoute(
    onOpenPrivacy: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onOpenWorkspaces: () -> Unit = {},
    onOpenTwoFactor: () -> Unit = {},
    onOpenBackups: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAccountSecurity: () -> Unit = {},
    onOpen: (NavKey) -> Unit = {},
    page: SettingsPage? = null,
    onOpenPage: (SettingsPage) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    workspaceViewModel: CurrentWorkspaceViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val workspace by workspaceViewModel.workspace.collectAsStateWithLifecycle()
    // Back from two-step verification: its status may have changed.
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(SettingsAction.RefreshUser)
        onPauseOrDispose {}
    }
    SettingsScreen(
        uiState,
        viewModel::onAction,
        onOpenPrivacy,
        onOpenLicenses,
        modifier,
        onBack,
        onOpenWorkspaces,
        workspace?.workspace,
        onOpenTwoFactor,
        onOpenBackups,
        onOpenNotifications,
        onOpenAccountSecurity,
        onOpen,
        page,
        onOpenPage,
    )
}

/** Which dialog is open; one at a time. */
private enum class Dialog { ATTACHMENT_SIZE, CURRENCY, THEME, FINGERPRINT_PASSWORD, PASSWORD, EXPORT, CLEAR_CACHE, SIGN_OUT, CHANGE_SERVER, DELETE_ACCOUNT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onOpenWorkspaces: () -> Unit = {},
    workspace: Workspace? = null,
    onOpenTwoFactor: () -> Unit = {},
    onOpenBackups: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAccountSecurity: () -> Unit = {},
    /** Opens a screen of the Organize section (categories, rules, ...). */
    onOpen: (NavKey) -> Unit = {},
    /** The group shown, or `null` for the first screen: the list of groups. */
    page: SettingsPage? = null,
    onOpenPage: (SettingsPage) -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val access = LocalWorkspaceAccess.current
    val activity = LocalActivity.current as? FragmentActivity
    // The store's subscription page opens in the store app (or the browser without it).
    val pageOpener = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    // The export password waits here while the file picker is open; never saved to disk.
    var exportPassword by remember { mutableStateOf<CharArray?>(null) }

    val identityPrompt = BiometricPromptText(
        title = stringResource(R.string.feature_settings_ui_confirm_identity),
        negativeButton = stringResource(R.string.feature_settings_ui_cancel),
    )

    /** Step-up authentication (AUTH-3) before [action]; skipped only when the device has no lock. */
    fun afterIdentityCheck(action: () -> Unit) {
        val host = activity ?: return
        scope.launch {
            when (host.confirmIdentity(identityPrompt)) {
                IdentityCheckResult.Confirmed, IdentityCheckResult.Unavailable -> action()
                IdentityCheckResult.Canceled -> Unit
                is IdentityCheckResult.Error -> onAction(
                    SettingsAction.FingerprintNotAuthenticated(
                        failed = true
                    )
                )
            }
        }
    }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            val password = exportPassword
            exportPassword = null
            if (uri == null) {
                password?.fill('\u0000')
            } else {
                onAction(SettingsAction.ExportBackup(password, uri.toString()))
            }
        }

    // The accountant export (business workspaces only); its launcher and sheet live in AccountantExport.
    var accountantSheet by remember { mutableStateOf(false) }

    // BiometricPrompt bound to the credential key, to turn "Use fingerprint" on.
    val fingerprintPrompt = BiometricPromptText(
        title = stringResource(R.string.feature_settings_ui_fingerprint_prompt),
        negativeButton = stringResource(R.string.feature_settings_ui_cancel),
    )
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(uiState.pendingFingerprintCipher) {
        val cipher = uiState.pendingFingerprintCipher ?: return@LaunchedEffect
        val result = activity?.authenticate(cipher, fingerprintPrompt)
            ?: BiometricResult.Error("No activity")
        currentOnAction(
            when (result) {
                is BiometricResult.Success -> SettingsAction.FingerprintAuthenticated(result.cipher)
                BiometricResult.Canceled -> SettingsAction.FingerprintNotAuthenticated(failed = false)
                is BiometricResult.Error -> SettingsAction.FingerprintNotAuthenticated(failed = true)
            },
        )
    }

    // Chosen in the list, waiting for the confirmation.
    var pendingCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    pendingCurrency?.let { code ->
        ConfirmDialog(
            title = stringResource(R.string.feature_settings_ui_primary_currency_title, code),
            body = stringResource(
                R.string.feature_settings_ui_primary_currency_body,
                code,
                uiState.user?.primaryCurrency.orEmpty()
            ),
            confirm = stringResource(R.string.feature_settings_ui_primary_currency_confirm),
            onConfirm = {
                pendingCurrency = null
                onAction(SettingsAction.SetPrimaryCurrency(code))
            },
            onDismiss = { pendingCurrency = null },
        )
    }

    val messageText = uiState.message?.let { messageText(it) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            currentOnAction(SettingsAction.MessageShown)
        }
    }

    // The user's initials, name and server in a medium bar that collapses to the back arrow on scroll.
    val topBarBehavior = rememberCollapsingTopAppBarBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(topBarBehavior.nestedScrollConnection),
        topBar = {
            if (page != null) {
                SecuroTopAppBar(title = stringResource(page.title), onBack = onBack)
            } else if (onBack != null) {
                SecuroMediumTopAppBar(
                    title = { ProfileTitle(uiState.user) },
                    subtitle = {
                        ProfileSubtitle(uiState.user, uiState.serverHost, uiState.preferences.maskServer)
                    },
                    collapsedTitle = { Text(stringResource(R.string.feature_settings_ui_title)) },
                    onBack = onBack,
                    scrollBehavior = topBarBehavior,
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        // Centered, at most the content width, on tablets; the whole width still scrolls.
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val side = dims.contentSidePadding(maxWidth)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side, end = side, bottom = dims.spacing.xxl),
            ) {
                val rowActions = SettingsRowActions(
                    onOpenWorkspaces = onOpenWorkspaces,
                    onOpenNotifications = onOpenNotifications,
                    onPickCurrency = { dialog = Dialog.CURRENCY },
                    onChangeServer = { dialog = Dialog.CHANGE_SERVER },
                    onSignOut = { dialog = Dialog.SIGN_OUT },
                    onDeleteAccount = { dialog = Dialog.DELETE_ACCOUNT },
                    onManageSubscription = { url -> runCatching { pageOpener.openUri(url) } },
                    onOpenBackups = { afterIdentityCheck(onOpenBackups) },
                    onExport = { afterIdentityCheck { dialog = Dialog.EXPORT } },
                    onAccountantExport = { afterIdentityCheck { accountantSheet = true } },
                    onClearCache = { dialog = Dialog.CLEAR_CACHE },
                    onKeepData = { onAction(SettingsAction.SetCacheRetention(it)) },
                )
                when (page) {
                    null -> {
                        if (uiState.serverUsesUserCa) item { UserCaWarning() }
                        if (uiState.deviceHasNoLock) item { DeviceLockWarning() }
                        settingsPages(showsOrganize = OrganizeItems.any { access.shows(it.module) }, onOpenPage = onOpenPage)
                        item { SectionTitle(R.string.feature_settings_ui_section_notifications) }
                        item {
                            BudgetNotificationsRow(uiState.preferences.budgetNotifications) {
                                onAction(SettingsAction.SetBudgetNotifications(it))
                            }
                        }
                        aboutSection(onOpenLicenses = onOpenLicenses)
                    }

                    SettingsPage.ACCOUNT -> accountSection(uiState, workspace, rowActions)
                    SettingsPage.ORGANIZE -> organizeSection(shows = access::shows, onOpen = onOpen)
                    SettingsPage.APPEARANCE -> appearanceSection(uiState.preferences, onAction, onOpenTheme = { dialog = Dialog.THEME })
                    SettingsPage.PRIVACY -> privacySection(
                        preferences = uiState.preferences,
                        onAction = onAction,
                        // Turning protection off needs the phone's lock (or fingerprint); back on doesn't.
                        onAllowScreenshots = { afterIdentityCheck { onAction(SettingsAction.SetAllowScreenshots(true)) } },
                        onOpenPrivacy = onOpenPrivacy,
                    )

                    SettingsPage.SECURITY -> {
                        if (uiState.deviceHasNoLock) item { DeviceLockWarning() }
                        securitySection(
                            uiState,
                            onFingerprint = { enable ->
                                if (enable) dialog = Dialog.FINGERPRINT_PASSWORD else afterIdentityCheck { onAction(SettingsAction.DisableFingerprint) }
                            },
                            onChangePassword = { afterIdentityCheck { dialog = Dialog.PASSWORD } },
                            // Spec AUTH-3: changing it needs the identity check first.
                            onOpenTwoFactor = { afterIdentityCheck(onOpenTwoFactor) },
                            onOpenAccountSecurity = onOpenAccountSecurity,
                        )
                    }

                    SettingsPage.TRANSACTIONS -> transactionsAndAttachmentsSections(
                        uiState.preferences,
                        onAction,
                        onOpenAttachmentSize = { dialog = Dialog.ATTACHMENT_SIZE },
                    )

                    SettingsPage.DATA -> dataSection(uiState, workspace, rowActions)
                }
            }
            // Over the list's top edge, so it never pushes the rows down while the server answers.
            WorkingBar(uiState.isWorking, Modifier.align(Alignment.TopCenter))
        }
    }

    when (dialog) {
        Dialog.ATTACHMENT_SIZE -> ChoiceSheet(
            title = stringResource(R.string.feature_settings_ui_attachment_size),
            options = ATTACHMENT_SIZE_CHOICES_MB.map { it to attachmentSizeLabel(it) },
            selected = uiState.preferences.attachmentMaxSizeMb,
            onSelect = { onAction(SettingsAction.SetAttachmentMaxSize(it)) },
            onDismiss = { dialog = null },
        )

        Dialog.CURRENCY -> CurrencyListScreen(
            selectedCode = uiState.user?.primaryCurrency.orEmpty(),
            currencies = uiState.currencies,
            onSelect = { chosen ->
                dialog = null
                // Picking the current one again changes nothing; another asks to confirm first.
                if (chosen.code != uiState.user?.primaryCurrency) pendingCurrency = chosen.code
            },
            onDismiss = { dialog = null },
        )

        Dialog.THEME -> ChoiceSheet(
            title = stringResource(R.string.feature_settings_ui_theme),
            options = ThemeMode.entries.map { it to stringResource(it.labelRes) },
            selected = uiState.preferences.theme,
            onSelect = { onAction(SettingsAction.SetTheme(it)) },
            onDismiss = { dialog = null },
            icon = { mode ->
                when (mode) {
                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessMedium
                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                }
            },
        )

        Dialog.FINGERPRINT_PASSWORD -> FingerprintPasswordDialog(
            onConfirm = { password ->
                dialog = null
                onAction(SettingsAction.EnableFingerprint(password))
            },
            onDismiss = { dialog = null },
        )

        Dialog.PASSWORD -> ChangePasswordDialog(
            onConfirm = { password ->
                dialog = null
                onAction(SettingsAction.ChangePassword(password))
            },
            onDismiss = { dialog = null },
        )

        Dialog.EXPORT -> ExportDialog(
            onConfirm = { password ->
                dialog = null
                exportPassword = password
                exportLauncher.launch("securo-backup-${LocalDate.now()}.zip")
            },
            onDismiss = { dialog = null },
        )

        Dialog.CLEAR_CACHE -> ConfirmDialog(
            title = stringResource(R.string.feature_settings_ui_clear_cache_title),
            body = stringResource(R.string.feature_settings_ui_clear_cache_confirm),
            confirm = stringResource(R.string.feature_settings_ui_clear_cache),
            onConfirm = {
                dialog = null
                onAction(SettingsAction.ClearCachedData)
            },
            destructive = true,
            onDismiss = { dialog = null },
        )

        Dialog.SIGN_OUT -> ConfirmDialog(
            title = stringResource(R.string.feature_settings_ui_sign_out_title),
            body = stringResource(R.string.feature_settings_ui_sign_out_body),
            confirm = stringResource(R.string.feature_settings_ui_sign_out),
            onConfirm = {
                dialog = null
                onAction(SettingsAction.SignOut)
            },
            destructive = true,
            onDismiss = { dialog = null },
        )

        Dialog.DELETE_ACCOUNT -> if (isHostedSecuro(uiState.serverHost)) {
            val context = LocalContext.current
            val uriHandler = LocalUriHandler.current
            val email = uiState.user?.email
                ?: stringResource(R.string.feature_settings_ui_delete_account_unknown_email)
            val subject = stringResource(R.string.feature_settings_ui_delete_account_mail_subject)
            val body = stringResource(R.string.feature_settings_ui_delete_account_mail_body, email)
            HostedDeleteAccountDialog(
                email = uiState.user?.email,
                onRequest = {
                    dialog = null
                    val intent = Intent(Intent.ACTION_SENDTO, HostedSecuro.deletionMailto(subject, body).toUri())
                    // No e-mail app: the privacy policy has the address and the other ways to ask.
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        uriHandler.openUri(HostedSecuro.PRIVACY_URL)
                    }
                },
                onDismiss = { dialog = null },
            )
        } else DeleteAccountDialog(
            email = uiState.user?.email,
            serverHost = uiState.serverHost,
            onSignOut = {
                dialog = null
                onAction(SettingsAction.SignOut)
            },
            onDismiss = { dialog = null },
        )

        Dialog.CHANGE_SERVER -> ConfirmDialog(
            title = stringResource(R.string.feature_settings_ui_change_server_title),
            body = stringResource(R.string.feature_settings_ui_change_server_body),
            confirm = stringResource(R.string.feature_settings_ui_change_server),
            onConfirm = {
                dialog = null
                afterIdentityCheck { onAction(SettingsAction.ChangeServer) }
            },
            destructive = true,
            onDismiss = { dialog = null },
        )

        null -> Unit
    }

    AccountantExport(
        open = accountantSheet,
        onOpenChange = { accountantSheet = it },
        onExport = { start, end, uri -> onAction(SettingsAction.ExportAccountant(start, end, uri)) },
    )
}
