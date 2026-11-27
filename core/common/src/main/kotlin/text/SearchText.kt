package com.usesecuro.core.common.text

import java.text.Normalizer

private val CombiningMarks = Regex("\\p{M}+")

/**
 * The form on-device searches compare: trimmed, lower case and without accents, so "cafe" finds
 * "Café" and "JOSE" finds "José".
 */
fun String.normalizedForSearch(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(CombiningMarks, "")
