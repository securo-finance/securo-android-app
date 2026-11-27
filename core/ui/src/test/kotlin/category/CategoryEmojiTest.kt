package com.usesecuro.core.ui.category

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [isEmojiIcon] tells an emoji icon (Securo 0.21) from a lucide name, which stays pure ASCII. */
class CategoryEmojiTest {

    @Test
    fun lucideNamesAndDefaultsAreNotEmoji() {
        listOf(
            "shopping-cart",
            "home",
            "user",
            DEFAULT_CATEGORY_ICON,
            DEFAULT_GROUP_ICON,
            "circle_help",
            "unknown-icon"
        ).forEach { assertFalse(it, isEmojiIcon(it)) }
    }

    @Test
    fun nullOrBlankIsNotEmoji() {
        assertFalse(isEmojiIcon(null))
        assertFalse(isEmojiIcon(""))
        assertFalse(isEmojiIcon("   "))
    }

    @Test
    fun emojiIconsAreDetected() {
        // Simple, multi-codepoint (surrogate pair), and one carrying a variation selector.
        listOf("🏠", "🎉", "🐶", "✈️", "❤️").forEach { assertTrue(it, isEmojiIcon(it)) }
    }

    @Test
    fun everyCuratedEmojiIsDetectedAsEmoji() {
        assertTrue(CategoryEmojis.isNotEmpty())
        CategoryEmojis.forEach { assertTrue(it.emoji, isEmojiIcon(it.emoji)) }
    }

    @Test
    fun curatedEmojiHaveNoDuplicates() {
        val emojis = CategoryEmojis.map { it.emoji }
        assertEquals(emojis.size, emojis.toSet().size)
    }
}
