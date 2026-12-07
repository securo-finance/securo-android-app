package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.feature.accounts.repositoryapi.Account

/** An account as the rule's pickers show it, with the mark Accounts gives it. */
internal fun Account.toPickerOption() = AccountOption(
    id,
    name,
    currency.value,
    currentBalance,
    institutionName,
    kind = AccountKind.fromName(type.name),
    logoUrl = institutionLogoUrl,
)
