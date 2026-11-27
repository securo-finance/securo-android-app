package com.usesecuro.core.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * The arrow from one item to the next in reading order ("A → B", "1 → 4"): "←" in a right-to-left
 * layout (Hebrew), where the next item sits on the left. An arrow character doesn't mirror by
 * itself, so a plain "→" there would point back at the first item.
 */
@Composable
@ReadOnlyComposable
fun forwardArrow(): String = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "←" else "→"
