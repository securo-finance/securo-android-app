package com.usesecuro.core.model

/**
 * A currency the Securo server accepts as an account's primary currency (`GET /api/currencies`,
 * configured per instance with `SUPPORTED_CURRENCIES`).
 */
data class SupportedCurrency(
    /** ISO 4217 code, e.g. `BRL`. */
    val code: String,
    val symbol: String,
    val name: String,
    /** Flag emoji; empty when the server has none for this code. */
    val flag: String,
) {
    companion object {
        /**
         * Securo's default list (`backend/app/api/currencies.py`), used when the server's list
         * cannot be loaded. Same order as the server's default `SUPPORTED_CURRENCIES`.
         */
        val Defaults: List<SupportedCurrency> = listOf(
            SupportedCurrency("USD", "$", "US Dollar", "🇺🇸"),
            SupportedCurrency("EUR", "€", "Euro", "🇪🇺"),
            SupportedCurrency("GBP", "£", "British Pound", "🇬🇧"),
            SupportedCurrency("BRL", "R$", "Real Brasileiro", "🇧🇷"),
            SupportedCurrency("CAD", "C$", "Canadian Dollar", "🇨🇦"),
            SupportedCurrency("AUD", "A$", "Australian Dollar", "🇦🇺"),
            SupportedCurrency("CHF", "Fr", "Swiss Franc", "🇨🇭"),
            SupportedCurrency("ARS", "$", "Peso Argentino", "🇦🇷"),
            SupportedCurrency("JPY", "¥", "Japanese Yen", "🇯🇵"),
            SupportedCurrency("MXN", "$", "Peso Mexicano", "🇲🇽"),
            SupportedCurrency("INR", "₹", "Indian Rupee", "🇮🇳"),
            SupportedCurrency("SEK", "kr", "Swedish Krona", "🇸🇪"),
            SupportedCurrency("DKK", "kr", "Danish Krone", "🇩🇰"),
            SupportedCurrency("NOK", "kr", "Norwegian Krone", "🇳🇴"),
            SupportedCurrency("PLN", "zł", "Polish Złoty", "🇵🇱"),
            SupportedCurrency("CZK", "Kč", "Czech Koruna", "🇨🇿"),
            SupportedCurrency("HUF", "Ft", "Hungarian Forint", "🇭🇺"),
            SupportedCurrency("RON", "lei", "Romanian Leu", "🇷🇴"),
            SupportedCurrency("CRC", "₡", "Costa Rican Colón", "🇨🇷"),
            SupportedCurrency("IDR", "Rp", "Indonesian Rupiah", "🇮🇩"),
            SupportedCurrency("COP", "$", "Peso Colombiano", "🇨🇴"),
            SupportedCurrency("CLP", "$", "Peso Chileno", "🇨🇱"),
            SupportedCurrency("DOP", "RD$", "Peso Dominicano", "🇩🇴"),
            SupportedCurrency("KZT", "₸", "Kazakhstani Tenge", "🇰🇿"),
            SupportedCurrency("RUB", "₽", "Russian Ruble", "🇷🇺"),
            SupportedCurrency("GTQ", "Q", "Guatemalan Quetzal", "🇬🇹"),
            SupportedCurrency("PHP", "₱", "Philippine Peso", "🇵🇭"),
            SupportedCurrency("UAH", "₴", "Ukrainian Hryvnia", "🇺🇦"),
            SupportedCurrency("NZD", "NZ$", "New Zealand Dollar", "🇳🇿"),
            SupportedCurrency("VND", "₫", "Vietnamese Dong", "🇻🇳"),
            SupportedCurrency("SGD", "S$", "Singapore Dollar", "🇸🇬"),
            SupportedCurrency("AZN", "₼", "Azerbaijani Manat", "🇦🇿"),
            SupportedCurrency("TRY", "₺", "Turkish Lira", "🇹🇷"),
            SupportedCurrency("PKR", "₨", "Pakistani Rupee", "🇵🇰"),
            SupportedCurrency("MDL", "L", "Moldovan Leu", "🇲🇩"),
            SupportedCurrency("AED", "د.إ", "UAE Dirham", "🇦🇪"),
            SupportedCurrency("THB", "฿", "Thai Baht", "🇹🇭"),
            SupportedCurrency("EGP", "E£", "Egyptian Pound", "🇪🇬"),
            SupportedCurrency("MYR", "RM", "Malaysian Ringgit", "🇲🇾"),
            SupportedCurrency("CNY", "¥", "Chinese Yuan", "🇨🇳"),
            SupportedCurrency("SAR", "ر.س", "Saudi Riyal", "🇸🇦"),
            SupportedCurrency("QAR", "ر.ق", "Qatari Riyal", "🇶🇦"),
            SupportedCurrency("JMD", "J$", "Jamaican Dollar", "🇯🇲"),
            SupportedCurrency("RSD", "RSD", "Serbian Dinar", "🇷🇸"),
            SupportedCurrency("MKD", "ден", "Macedonian Denar", "🇲🇰"),
            SupportedCurrency("HKD", "HK$", "Hong Kong Dollar", "🇭🇰"),
            SupportedCurrency("TWD", "NT$", "New Taiwan Dollar", "🇹🇼"),
            SupportedCurrency("ZAR", "R", "South African Rand", "🇿🇦"),
            SupportedCurrency("GEL", "₾", "Georgian Lari", "🇬🇪"),
            // Securo 0.19 (PEN, UYU in the selector) and 0.20 (ILS).
            SupportedCurrency("PEN", "S/", "Peruvian Sol", "🇵🇪"),
            SupportedCurrency("UYU", "\$U", "Uruguayan Peso", "🇺🇾"),
            SupportedCurrency("ILS", "₪", "Israeli New Shekel", "🇮🇱"),
        )
    }
}

/** Case-insensitive match on code, name or symbol, for search fields. */
fun SupportedCurrency.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return code.contains(q, ignoreCase = true) ||
            name.contains(q, ignoreCase = true) ||
            symbol.contains(q, ignoreCase = true)
}
