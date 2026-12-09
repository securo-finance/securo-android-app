package com.usesecuro.core.ui.category

import org.junit.Assert.assertEquals
import org.junit.Test

/** [pickerStartIndex] opens each picker tab at the heading of the chosen item's section, or its top. */
class PickerStartIndexTest {

    @Test
    fun nothingChosenOpensBothTabsAtTheTop() {
        assertEquals(0, pickerStartIndex(emojiMode = false, selected = null))
        assertEquals(0, pickerStartIndex(emojiMode = true, selected = null))
    }

    @Test
    fun anIconOpensTheEmojiTabAtItsTop() {
        val icon = CategoryIconSections.last().icons.first().name
        assertEquals(0, pickerStartIndex(emojiMode = true, selected = icon))
    }

    @Test
    fun anEmojiOpensTheIconsTabAtItsTop() {
        val emoji = CategoryEmojiSections.last().emojis.first().emoji
        assertEquals(0, pickerStartIndex(emojiMode = false, selected = emoji))
    }

    @Test
    fun aChosenIconOpensAtItsSectionHeading() {
        val third = CategoryIconSections[2]
        val heading = CategoryIconSections.take(2).sumOf { 1 + it.icons.size }
        assertEquals(heading, pickerStartIndex(emojiMode = false, selected = third.icons.last().name))
    }

    @Test
    fun aChosenEmojiOpensAtItsSectionHeading() {
        val last = CategoryEmojiSections.last()
        val heading = CategoryEmojiSections.dropLast(1).sumOf { 1 + it.emojis.size }
        assertEquals(heading, pickerStartIndex(emojiMode = true, selected = last.emojis.last().emoji))
    }
}
