package com.usesecuro.feature.accounts.ui

import com.usesecuro.core.ui.category.categoryIcon
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.feature.accounts.ui.component.iconName
import com.usesecuro.feature.accounts.ui.component.kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** An account without a bank logo shows its type's icon, as the web's `AccountIcon` does. */
class AccountTypeIconTest {

    @Test
    fun everyTypeUsesTheWebsIcon() {
        val expected = mapOf(
            AccountType.CHECKING to "building-2",
            AccountType.SAVINGS to "piggy-bank",
            AccountType.CREDIT_CARD to "credit-card",
            AccountType.LOAN to "landmark",
            AccountType.INVESTMENT to "trending-up",
            AccountType.WALLET to "wallet",
        )
        assertEquals(expected, AccountType.entries.associateWith { it.iconName })
    }

    /** Pickers in other features look the kind up by the type's name: it must find the same one. */
    @Test
    fun everyTypeIsFoundByNameAsItsOwnKind() {
        AccountType.entries.forEach { assertEquals(it.kind, AccountKind.fromName(it.name)) }
        assertEquals(AccountType.entries.size, AccountKind.entries.size)
    }

    @Test
    fun everyTypeHasItsOwnKnownGlyph() {
        val unknown = categoryIcon("not-a-lucide-name")
        val glyphs = AccountType.entries.map { categoryIcon(it.iconName) }
        glyphs.forEach { assertNotEquals(unknown, it) }
        assertEquals(AccountType.entries.size, glyphs.toSet().size)
    }
}
