package com.usesecuro.core.ui.category

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Every lucide name the picker offers draws its own icon, as on the web. */
class CategoryIconsTest {

    @Test
    fun everyPickerIconIsDistinct() {
        val icons = CategoryIconSections.flatMap { it.icons }
        val shared = icons.groupBy { it.vector }.values.filter { it.size > 1 }.map { group -> group.map { it.name } }
        assertEquals(emptyList<List<String>>(), shared)
    }

    @Test
    fun petsHaveTheirOwnDrawings() {
        val dog = categoryIcon("dog")
        val cat = categoryIcon("cat")
        val paw = categoryIcon("paw-print")
        assertNotEquals(dog, cat)
        assertNotEquals(dog, paw)
        assertNotEquals(cat, paw)
    }
}
