package com.usesecuro.core.ui.money

/**
 * What privacy mode (`LocalHideAmounts`) shows instead of a number, in text built outside
 * [MoneyText] (a formatted line, a chart label). [MoneyText] masks with its own, longer value.
 */
const val MASKED_AMOUNT = "••••"

/** A masked quantity of units (shares, coins), shorter than an amount. */
const val MASKED_QUANTITY = "••"
