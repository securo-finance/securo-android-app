package com.usesecuro.core.ui.dialog

import org.junit.Assert.assertEquals
import org.junit.Test

class DialogToneTest {

    @Test
    fun `a plain dialog is neutral`() {
        assertEquals(DialogTone.NEUTRAL, dialogTone(destructive = false, success = false))
    }

    @Test
    fun `a job that worked reads as success`() {
        assertEquals(DialogTone.SUCCESS, dialogTone(destructive = false, success = true))
    }

    @Test
    fun `destroying wins over success`() {
        assertEquals(DialogTone.DESTRUCTIVE, dialogTone(destructive = true, success = true))
    }
}
