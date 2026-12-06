package com.usesecuro.feature.groups.ui.search

import com.usesecuro.core.designsystem.theme.listItemMotion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.SecuroFilledTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.groups.ui.GroupFilter
import com.usesecuro.feature.groups.ui.GroupRow
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.groups.ui.filteredBy

/** The matching groups; [total] is how many groups are saved on the device. */
internal data class GroupSearchResults(val groups: List<SplitGroup>, val total: Int)

/** Searches every cached group (active and archived) by its name or a member's, ignoring case and accents. */
@HiltViewModel
internal class GroupSearchViewModel @Inject constructor(
    repository: GroupsRepository,
    @Dispatcher(Default) defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** `null` until loaded. */
    @OptIn(FlowPreview::class)
    val results: StateFlow<GroupSearchResults?> = combine(
        repository.observeGroups(),
        _query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILLIS },
    ) { groups, query ->
        GroupSearchResults(groups.filteredBy(GroupFilter.ALL, query), groups.size)
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onQueryChange(query: String) {
        _query.value = query
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 150L
    }
}

@Composable
internal fun GroupSearchRoute(
    onOpenGroup: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: GroupSearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    GroupSearchScreen(query, results, viewModel::onQueryChange, onOpenGroup, onBack)
}

/** Full-screen search, like the payees one: Back, the search field in the top bar, groups below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupSearchScreen(
    query: String,
    results: GroupSearchResults?,
    onQueryChange: (String) -> Unit,
    onOpenGroup: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val focusManager = LocalFocusManager.current
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = {
                    // The keyboard opens once the screen has finished sliding in.
                    val focusRequester = rememberAutoFocus()
                    SecuroFilledTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.feature_groups_ui_search)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                },
                onBack = onBack,
                actions = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.feature_groups_ui_clear_search)
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            when {
                results == null -> ShimmerList()
                results.total == 0 -> Message(stringResource(R.string.feature_groups_ui_empty_title))
                results.groups.isEmpty() -> Message(stringResource(R.string.feature_groups_ui_no_match))
                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = dims.spacing.l),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(results.groups, key = { it.id }) { group ->
                        GroupRow(group, onClick = { onOpenGroup(group.id) }, modifier = listItemMotion())
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    val dims = MaterialTheme.dims
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(dims.spacing.xl),
    )
}
