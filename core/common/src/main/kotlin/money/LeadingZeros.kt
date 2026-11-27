package com.usesecuro.core.common.money

/**
 * A number as typed, without the zeros that lead nowhere: `007` is `7`, `0012,5` is `12,5`, `-05`
 * is `-5`; a lone `0` stays, and so does the zero before a decimal separator (`0,50`, `0.5`). A
 * separator typed first gets its zero (`,` is `0,`). Anything after the whole part is left as it is.
 */
fun withoutLeadingZeros(text: String): String {
    val sign = if (text.startsWith(MINUS)) MINUS.toString() else ""
    val body = text.removePrefix(sign)
    val wholeEnd = body.indexOfFirst { !it.isDigit() }.let { if (it < 0) body.length else it }
    val whole = body.substring(0, wholeEnd)
    val rest = body.substring(wholeEnd)
    val trimmed = whole.trimStart(ZERO).ifEmpty { if (whole.isNotEmpty()) ZERO.toString() else "" }
    // A separator with nothing before it gets its zero.
    val withZero = if (trimmed.isEmpty() && rest.firstOrNull()
            ?.let { it in DECIMAL_SEPARATORS } == true
    ) ZERO.toString() else trimmed
    return sign + withZero + rest
}

private const val MINUS = '-'
private const val ZERO = '0'
private const val DECIMAL_SEPARATORS = ",."
