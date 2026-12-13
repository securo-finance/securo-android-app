package com.usesecuro.feature.invoices.ui.products

import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount

@Composable
internal fun ProductsRoute(
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProductsScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onArchived = viewModel::showArchived,
        onSearch = viewModel::search,
        onOpen = onOpen,
        onCreate = onCreate,
        onDismissMessage = viewModel::dismissMessage,
        onBack = onBack,
        modifier = modifier,
    )
}

/** The catalog: a search, Active · Archived, and one row per product with its kind, prices and use. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProductsScreen(
    uiState: ProductsUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onArchived: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { invoicesErrorText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onDismissMessage()
        }
    }
    val notAvailable = uiState.error == InvoicesError.NOT_AVAILABLE
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_invoices_ui_products_title),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite && !notAvailable) {
                SecuroExtendedFab(
                    onClick = onCreate,
                    text = stringResource(R.string.feature_invoices_ui_product_new),
                )
            }
        },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = side,
                        end = side,
                        top = dims.spacing.s,
                        bottom = dims.layout.fabClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    item(key = ProductsScreenItem.SEARCH.key) {
                        SecuroTextField(
                            value = uiState.query,
                            onValueChange = onSearch,
                            placeholder = { Text(stringResource(R.string.feature_invoices_ui_products_search)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = ProductsScreenItem.FILTERS.key) {
                        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                            FilterChip(
                                selected = !uiState.archived,
                                onClick = { onArchived(false) },
                                label = { Text(stringResource(R.string.feature_invoices_ui_products_active)) })
                            FilterChip(
                                selected = uiState.archived,
                                onClick = { onArchived(true) },
                                label = { Text(stringResource(R.string.feature_invoices_ui_products_archived)) })
                        }
                    }
                    productItems(uiState, onRetry, onOpen)
                }
            }
        }
    }
}

private fun LazyListScope.productItems(
    uiState: ProductsUiState,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit
) {
    val products = uiState.products
    when {
        products == null && uiState.error != null -> emptyStateItem(key = ProductsScreenItem.ERROR.key) {
            ErrorState(
                message = invoicesErrorText(uiState.error),
                onRetry = onRetry,
                modifier = Modifier.fillMaxWidth()
            )
        }

        products == null -> item(key = ProductsScreenItem.LOADING.key) { ShimmerList(rows = LOADING_ROWS) }
        products.isEmpty() -> emptyStateItem(key = ProductsScreenItem.EMPTY.key) {
            EmptyState(
                message = stringResource(
                    when {
                        uiState.query.isNotBlank() -> R.string.feature_invoices_ui_products_no_match
                        uiState.archived -> R.string.feature_invoices_ui_products_none_archived
                        else -> R.string.feature_invoices_ui_products_empty
                    },
                ),
                icon = rememberVectorPainter(Icons.Rounded.Inventory2).takeIf { uiState.query.isBlank() && !uiState.archived },
                modifier = Modifier.fillMaxWidth()
                    .padding(top = MaterialTheme.dims.layout.loadingTop),
            )
        }

        else -> items(products, key = { it.id }) { product ->
            ProductRow(
                product,
                onClick = { onOpen(product.id) },
                modifier = listItemMotion(),
            )
        }
    }
}

/** A product: name and first price, kind and unit, how many prices and invoices. */
@Composable
internal fun ProductRow(product: Product, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(
        modifier.fillMaxWidth().clip(RoundedCornerShape(dims.corner.largePlus))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                product.prices.firstOrNull { it.active }?.let {
                    Amount(
                        it.unitPrice,
                        it.currency,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            val kind = stringResource(product.kind.labelRes)
            Text(
                listOfNotNull(kind, product.unit?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                listOf(
                    pluralStringResource(
                        R.plurals.feature_invoices_ui_product_prices,
                        product.prices.size,
                        product.prices.size
                    ),
                    pluralStringResource(
                        R.plurals.feature_invoices_ui_product_invoices,
                        product.invoiceCount,
                        product.invoiceCount
                    ),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val LOADING_ROWS = 5

/** This file's fixed list rows, by key. */
private enum class ProductsScreenItem(val key: String) {
    SEARCH("search"),
    FILTERS("filters"),
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
}
