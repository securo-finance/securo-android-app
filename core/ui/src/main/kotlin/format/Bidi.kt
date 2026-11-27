package com.usesecuro.core.ui.format

import java.util.Locale

/**
 * [text] as one left-to-right unit when [locale] writes right to left (Hebrew): wrapped in the
 * Unicode isolate marks U+2066 … U+2069. A sign or currency code at the edge of a number is
 * otherwise placed by the surrounding Hebrew, so "+DOP 42.50" showed as "DOP 42.50+" and "−8%" as
 * "8%−". Other languages get [text] unchanged.
 */
fun isolateLtr(text: String, locale: Locale): String =
    if (locale.language in RIGHT_TO_LEFT_LANGUAGES) {
        // Java's Hebrew number formats put right-to-left marks around the currency; inside the
        // isolate they would swallow the space ("1,082.00DOP"), and the isolate already orders it.
        LEFT_TO_RIGHT_ISOLATE + text.filterNot { it in DIRECTION_MARKS } + POP_DIRECTIONAL_ISOLATE
    } else {
        text
    }

/** Language codes that write right to left; Java reports Hebrew as "iw" (older) or "he". */
private val RIGHT_TO_LEFT_LANGUAGES = setOf("iw", "he", "ar", "fa", "ur", "yi", "ji")

// Built from code points: invisible direction characters written in source read as spoofing (lint).
private val LEFT_TO_RIGHT_ISOLATE = Char(0x2066).toString()
private val POP_DIRECTIONAL_ISOLATE = Char(0x2069).toString()

/** Left-to-right and right-to-left marks (U+200E, U+200F) and the Arabic letter mark (U+061C). */
private val DIRECTION_MARKS = setOf(Char(0x200E), Char(0x200F), Char(0x061C))
