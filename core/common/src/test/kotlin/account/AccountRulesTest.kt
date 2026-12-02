package com.usesecuro.core.common.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AccountRulesTest {
    @Test
    fun validatesEmail() {
        assertTrue(AccountRules.isValidEmail(" alex@example.com "))
        assertFalse(AccountRules.isValidEmail("alex@example"))
        assertFalse(AccountRules.isValidEmail("alex example.com"))
    }

    @Test
    fun passwordNeedsEightCharacters() {
        assertFalse(AccountRules.isValidPassword("1234567"))
        assertTrue(AccountRules.isValidPassword("12345678"))
    }

    @Test
    fun validatesCurrency() {
        assertTrue(AccountRules.isValidCurrency("brl"))
        assertFalse(AccountRules.isValidCurrency("XYZ"))
        assertFalse(AccountRules.isValidCurrency("EURO"))
    }

    @Test
    fun defaultsFromLocale() {
        assertEquals("BRL", AccountRules.defaultCurrency(Locale.forLanguageTag("pt-BR")))
        assertEquals("USD", AccountRules.defaultCurrency(Locale.ENGLISH))
    }

    @Test
    fun mapsDeviceLanguageToSecuroLanguage() {
        assertEquals("pt-BR", AccountRules.securoLanguage(Locale.forLanguageTag("pt-PT")))
        assertEquals("de", AccountRules.securoLanguage(Locale.GERMANY))
        assertEquals("en", AccountRules.securoLanguage(Locale.JAPAN))
        assertEquals("zh-CN", AccountRules.securoLanguage(Locale.SIMPLIFIED_CHINESE))
    }
}
