package com.usesecuro.feature.connections.ui.connect

import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.Institution
import com.usesecuro.feature.connections.ui.R
import com.usesecuro.feature.connections.ui.connectionsErrorText
import com.usesecuro.feature.connections.ui.openInBrowser

@Composable
internal fun ConnectBankRoute(
    provider: String?,
    reconnectId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectBankViewModel = hiltViewModel<ConnectBankViewModel, ConnectBankViewModel.Factory>(
        key = "connect-bank-$provider-$reconnectId",
        creationCallback = { factory -> factory.create(provider, reconnectId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(uiState.openUrl) {
        uiState.openUrl?.let { viewModel.urlOpened(context.openInBrowser(it)) }
    }
    LaunchedEffect(uiState.connected) {
        if (uiState.connected) onBack()
    }
    ConnectBankScreen(
        uiState = uiState,
        actions = ConnectBankActions(
            onRetryProviders = viewModel::loadProviders,
            onChoose = viewModel::choose,
            onChooseCountry = viewModel::chooseCountry,
            onRetryBanks = viewModel::retryBanks,
            onSearchBanks = viewModel::searchBanks,
            onChooseBank = viewModel::chooseBank,
            onTokenChange = viewModel::setToken,
            onSyncAssetsChange = viewModel::setSyncAssets,
            onConnectWithToken = viewModel::connectWithToken,
            onOpenWeb = viewModel::openWeb,
            onOpenProviderPage = viewModel::openProviderPage,
            onDismissNoBrowser = viewModel::dismissNoBrowser,
        ),
        onStepBack = { if (!viewModel.stepBack()) onBack() },
        onDone = onBack,
        modifier = modifier,
    )
}

/** What the connect screen's controls do. */
internal data class ConnectBankActions(
    val onRetryProviders: () -> Unit = {},
    val onChoose: (BankProvider) -> Unit = {},
    val onChooseCountry: (String) -> Unit = {},
    val onRetryBanks: () -> Unit = {},
    val onSearchBanks: (String) -> Unit = {},
    val onChooseBank: (Institution) -> Unit = {},
    val onTokenChange: (String) -> Unit = {},
    val onSyncAssetsChange: (Boolean) -> Unit = {},
    val onConnectWithToken: () -> Unit = {},
    val onOpenWeb: () -> Unit = {},
    val onOpenProviderPage: (String) -> Unit = {},
    val onDismissNoBrowser: () -> Unit = {},
)

@Composable
internal fun ConnectBankScreen(
    uiState: ConnectBankUiState,
    actions: ConnectBankActions,
    onStepBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val step = uiState.step
    val renewing = step is ConnectStep.Token && step.reconnectId != null
    BackHandler(enabled = step != ConnectStep.ChooseProvider && !renewing, onBack = onStepBack)
    val snackbarHostState = remember { SnackbarHostState() }
    val noBrowser = stringResource(R.string.feature_connections_ui_no_browser)
    LaunchedEffect(uiState.noBrowser) {
        if (uiState.noBrowser) {
            snackbarHostState.showSnackbar(noBrowser)
            actions.onDismissNoBrowser()
        }
    }
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val locale = LocalLocale.current.platformLocale
    val countries =
        remember(uiState.countries, locale) { countryNames(uiState.countries.orEmpty(), locale) }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (renewing) R.string.feature_connections_ui_renew_title else R.string.feature_connections_ui_connect),
                onBack = onStepBack,
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = side,
                    end = side,
                    top = dims.spacing.l,
                    bottom = dims.spacing.xl
                ),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                if (!canWrite) {
                    item(key = ConnectBankScreenItem.READ_ONLY.key) { ReadOnlyNotice() }
                } else {
                    when (step) {
                        ConnectStep.ChooseProvider -> providerItems(uiState, actions)
                        is ConnectStep.Token -> item(key = ConnectBankScreenItem.TOKEN.key) {
                            TokenStep(
                                step,
                                uiState,
                                actions
                            )
                        }

                        is ConnectStep.Country -> {
                            item(key = ConnectBankScreenItem.NOTE.key) { BrowserNote() }
                            listItems(uiState, onRetry = actions.onRetryBanks) {
                                items(
                                    countries,
                                    key = { "c-${it.first}" }) { (code, name) ->
                                    CountryRow(
                                        name,
                                        onClick = { actions.onChooseCountry(code) })
                                }
                            }
                        }

                        is ConnectStep.Bank -> {
                            item(key = ConnectBankScreenItem.SEARCH.key) {
                                BankSearchField(
                                    uiState.bankSearch,
                                    actions.onSearchBanks
                                )
                            }
                            listItems(uiState, onRetry = actions.onRetryBanks) {
                                val banks = uiState.shownBanks.orEmpty()
                                if (banks.isEmpty()) {
                                    emptyStateItem(key = ConnectBankScreenItem.NONE.key) {
                                        EmptyState(
                                            message = stringResource(
                                                R.string.feature_connections_ui_no_banks
                                            ), modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                items(banks, key = { "b-${it.name}" }) { bank ->
                                    BankRow(
                                        bank,
                                        onClick = { actions.onChooseBank(bank) })
                                }
                            }
                        }

                        is ConnectStep.WebOnly -> item(key = ConnectBankScreenItem.WEB.key) {
                            WebOnlyStep(
                                step.provider,
                                hasWeb = uiState.webUrl != null,
                                onOpenWeb = actions.onOpenWeb
                            )
                        }

                        is ConnectStep.InBrowser -> item(key = ConnectBankScreenItem.BROWSER.key) {
                            InBrowserStep(
                                step.bank,
                                onDone = onDone
                            )
                        }
                    }
                }
            }
        }
    }
    if (uiState.isWorking && step is ConnectStep.Bank) LoadingDialog(text = stringResource(R.string.feature_connections_ui_opening))
}

private fun LazyListScope.providerItems(uiState: ConnectBankUiState, actions: ConnectBankActions) {
    val providers = uiState.providers
    when {
        providers == null && uiState.loadError != null -> emptyStateItem(key = ConnectBankScreenItem.ERROR.key) {
            ErrorState(
                message = connectionsErrorText(uiState.loadError, null),
                onRetry = actions.onRetryProviders,
                modifier = Modifier.fillMaxWidth()
            )
        }

        providers == null -> item(key = ConnectBankScreenItem.LOADING.key) { ShimmerList(rows = 3) }
        providers.isEmpty() -> emptyStateItem(key = ConnectBankScreenItem.EMPTY.key) {
            EmptyState(
                message = stringResource(R.string.feature_connections_ui_unavailable),
                title = stringResource(R.string.feature_connections_ui_empty_title),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        else -> {
            item(key = ConnectBankScreenItem.INTRO.key) { StepTitle(stringResource(R.string.feature_connections_ui_choose_provider)) }
            items(providers, key = { it.name }) { provider ->
                ProviderRow(
                    provider,
                    onClick = { actions.onChoose(provider) })
            }
        }
    }
}

/** The country or bank list, or its loading, failure. */
private fun LazyListScope.listItems(
    uiState: ConnectBankUiState,
    onRetry: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    when {
        uiState.isLoadingBanks -> item(key = ConnectBankScreenItem.LOADING.key) { ShimmerList(rows = 6) }
        uiState.failure != null && !uiState.isWorking && (uiState.countries == null || uiState.step is ConnectStep.Bank && uiState.banks == null) ->
            emptyStateItem(key = ConnectBankScreenItem.ERROR.key) {
                ErrorState(
                    message = connectionsErrorText(uiState.failure, uiState.failureDetail),
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxWidth()
                )
            }

        else -> {
            uiState.failure?.let { failure ->
                item(key = ConnectBankScreenItem.FAILURE.key) {
                    FailureText(
                        connectionsErrorText(failure, uiState.failureDetail)
                    )
                }
            }
            content()
        }
    }
}

/** This file's fixed list rows, by key. */
private enum class ConnectBankScreenItem(val key: String) {
    READ_ONLY("read-only"),
    TOKEN("token"),
    NOTE("note"),
    SEARCH("search"),
    NONE("none"),
    WEB("web"),
    BROWSER("browser"),
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
    INTRO("intro"),
    FAILURE("failure"),
}
