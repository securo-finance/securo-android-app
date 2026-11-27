package com.usesecuro.feature.transactions.ui.editor

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CoroutineScope
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.createNamed
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult

/** What creating from a picker's search gave: the new option, or why it failed. */
internal sealed interface Creation<out T> {
    data class Created<T>(val option: T) : Creation<T>

    data class Failed(val status: CreateStatus) : Creation<Nothing>
}

/**
 * "Create “…”" in the category list and the payee sheet (Securo 0.16.2). Both are online only,
 * like every category and payee change: Securo makes the item, its cache follows, and the form
 * gets the option to select.
 */
internal class PickerCreation(
    private val categoriesRepository: CategoriesRepository,
    private val payeesRepository: PayeesRepository,
    /** The form's state: a created item joins its options and is selected. */
    private val state: MutableStateFlow<TransactionEditorUiState>,
    private val scope: CoroutineScope,
) {
    /** "Create “…”" in the category list: Securo makes the category, then the form selects it. */
    fun createCategory(name: String) {
        val current = state.value
        if (current.isReadOnly || current.isFee || current.categoryCreate.isCreating || name.isBlank()) return
        state.update { it.copy(categoryCreate = CreateStatus(isCreating = true)) }
        scope.launch {
            when (val result = category(name)) {
                is Creation.Created -> state.update { s ->
                    s.copy(
                        categories = s.categories.including(result.option),
                        form = s.form.copy(categoryId = result.option.id),
                        categoryCreate = CreateStatus()
                    )
                }

                is Creation.Failed -> state.update { it.copy(categoryCreate = result.status) }
            }
        }
    }

    /** "Create “…”" in the payee sheet: Securo makes the payee, then the form selects it. */
    fun createPayee(name: String) {
        val current = state.value
        if (current.isReadOnly || current.isFee || current.payeeCreate.isCreating || name.isBlank()) return
        state.update { it.copy(payeeCreate = CreateStatus(isCreating = true)) }
        scope.launch {
            when (val result = payee(name)) {
                is Creation.Created -> state.update { s ->
                    s.copy(
                        payees = s.payees.including(result.option),
                        form = s.form.copy(payeeId = result.option.id),
                        payeeCreate = CreateStatus()
                    )
                }

                is Creation.Failed -> state.update { it.copy(payeeCreate = result.status) }
            }
        }
    }

    /**
     * Renames an existing payee from the picker (Securo 0.22 #1662): Securo updates it, the cache
     * follows and the form's option takes the new name. The current type and notes are kept, since
     * the update replaces them.
     */
    fun editPayee(id: String, name: String) {
        val current = state.value
        val trimmed = name.trim()
        if (current.isReadOnly || current.payeeEdit.isCreating || trimmed.isBlank()) return
        state.update { it.copy(payeeEdit = CreateStatus(isCreating = true)) }
        scope.launch {
            when (val failure = renamePayee(id, trimmed)) {
                null -> state.update { s ->
                    s.copy(
                        payees = s.payees.map { if (it.id == id) it.copy(name = trimmed) else it }
                            .sortedWith(PayeeOrder),
                        payeeEdit = CreateStatus(),
                    )
                }

                else -> state.update { it.copy(payeeEdit = failure) }
            }
        }
    }

    /** Keeps the payee's type and notes: the update sends all three, so a name-only draft clears them. */
    private suspend fun renamePayee(id: String, name: String): CreateStatus? {
        val existing = payeesRepository.observePayee(id).first()
        val result = payeesRepository.update(
            id,
            PayeeDraft(name = name, type = existing?.type, notes = existing?.notes),
        )
        return when (result) {
            is PayeesResult.Success -> null
            is PayeesResult.Failure -> when (result.error) {
                PayeesError.OFFLINE -> CreateStatus(failure = CreateFailure.OFFLINE)
                PayeesError.READ_ONLY -> CreateStatus(failure = CreateFailure.READ_ONLY)
                else -> CreateStatus(failure = CreateFailure.FAILED, detail = result.message)
            }
        }
    }

    fun clearErrors() {
        state.update {
            it.copy(
                categoryCreate = it.categoryCreate.withoutFailure(),
                payeeCreate = it.payeeCreate.withoutFailure(),
                payeeEdit = it.payeeEdit.withoutFailure()
            )
        }
    }

    suspend fun category(name: String): Creation<CategoryOption> =
        when (val result = categoriesRepository.createNamed(name)) {
            is CategoriesResult.Success -> with(result.value) {
                Creation.Created(
                    CategoryOption(
                        id,
                        this.name,
                        color,
                        groupName = null,
                        icon = icon
                    )
                )
            }

            is CategoriesResult.Failure -> Creation.Failed(
                when (result.error) {
                    CategoriesError.OFFLINE -> CreateStatus(failure = CreateFailure.OFFLINE)
                    CategoriesError.READ_ONLY -> CreateStatus(failure = CreateFailure.READ_ONLY)
                    else -> CreateStatus(failure = CreateFailure.FAILED, detail = result.message)
                },
            )
        }

    /** Securo's web sends only the name: the type stays unknown. */
    suspend fun payee(name: String): Creation<PayeeOption> {
        val trimmed = name.trim()
        return when (val result = payeesRepository.create(PayeeDraft(name = trimmed))) {
            is PayeesResult.Success -> Creation.Created(
                PayeeOption(
                    result.value,
                    trimmed,
                    isFavorite = false
                )
            )

            is PayeesResult.Failure -> Creation.Failed(
                when (result.error) {
                    PayeesError.OFFLINE -> CreateStatus(failure = CreateFailure.OFFLINE)
                    PayeesError.READ_ONLY -> CreateStatus(failure = CreateFailure.READ_ONLY)
                    else -> CreateStatus(failure = CreateFailure.FAILED, detail = result.message)
                },
            )
        }
    }
}

/** The list with [created] in it (once), so the form can show it before the cache is read again. */
internal fun List<CategoryOption>.including(created: CategoryOption): List<CategoryOption> =
    if (any { it.id == created.id }) this else this + created

/** Favorites first, then by name, like the payees the form loads. */
internal fun List<PayeeOption>.including(created: PayeeOption): List<PayeeOption> =
    (if (any { it.id == created.id }) this else this + created).sortedWith(PayeeOrder)

internal val PayeeOrder: Comparator<PayeeOption> =
    compareByDescending<PayeeOption> { it.isFavorite }.thenBy { it.name.lowercase() }

/** A failure is forgotten when the search changes; a creation still running keeps its spinner. */
internal fun CreateStatus.withoutFailure(): CreateStatus = if (isCreating) this else CreateStatus()
