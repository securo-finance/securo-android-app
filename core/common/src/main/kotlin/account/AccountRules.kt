package com.usesecuro.core.common.account

import java.util.Currency
import java.util.Locale

/**
 * Account form rules shared by first-run setup (onboarding) and registration (auth). They match
 * the Securo web pages, so the server and the app agree on what is valid.
 */
object AccountRules {
    /** The web setup and register pages require at least 8 characters. */
    const val MIN_PASSWORD_LENGTH = 8

    const val DEFAULT_CURRENCY = "USD"

    /** ISO 4217 codes have three letters. */
    const val CURRENCY_CODE_LENGTH = 3

    private val EmailRegex = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

    fun isValidEmail(email: String): Boolean = EmailRegex.matches(email.trim())

    fun isValidPassword(password: String): Boolean = password.length >= MIN_PASSWORD_LENGTH

    fun isValidCurrency(code: String): Boolean {
        val trimmed = code.trim()
        return trimmed.length == CURRENCY_CODE_LENGTH && runCatching { Currency.getInstance(trimmed.uppercase(Locale.ROOT)) }.isSuccess
    }

    /** ISO 4217 code for [locale]'s country; USD when the locale has none. */
    fun defaultCurrency(locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(locale).currencyCode }.getOrDefault(DEFAULT_CURRENCY)

    /** Maps a device language to one Securo supports; English otherwise. */
    fun securoLanguage(locale: Locale = Locale.getDefault()): String = when (locale.language) {
        SecuroLanguages.PORTUGUESE.language -> "pt-BR"
        SecuroLanguages.SPANISH.language, SecuroLanguages.FRENCH.language, SecuroLanguages.GERMAN.language -> locale.language
        // Securo 0.24 speaks Simplified Chinese.
        SecuroLanguages.CHINESE.language -> "zh-CN"
        else -> SecuroLanguages.ENGLISH.language
    }
}

enum class SecuroLanguages(val language: String) {
    PORTUGUESE("pt"),
    SPANISH("es"),
    FRENCH("fr"),
    GERMAN("de"),
    CHINESE("zh"),
    ENGLISH("en")
}
