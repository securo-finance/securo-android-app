package com.usesecuro.securoapp

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.usesecuro.core.ui.form.SecuroTextField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose gives accessibility services a password field's text as typed, masked or not. The
 * password field marks it sensitive data, so on Android 14+ only accessibility tools (screen
 * readers) can read it, as with the system's own password fields; other fields stay readable.
 */
@RunWith(AndroidJUnit4::class)
class PasswordFieldAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aHiddenPasswordIsSensitiveData() = assertSensitive(visible = false)

    @Test
    fun aShownPasswordIsSensitiveDataToo() = assertSensitive(visible = true)

    private fun assertSensitive(visible: Boolean) {
        compose.setContent { SecuroTextField(value = "", onValueChange = {}, passwordVisible = visible) }
        compose.onNode(hasSetTextAction()).performTextInput("secret")

        val node = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertEquals(true, node.config.getOrNull(SemanticsProperties.IsSensitiveData))
    }

    @Test
    fun anOrdinaryFieldIsNot() {
        compose.setContent { SecuroTextField(value = "Groceries", onValueChange = {}) }

        val node = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertNull(node.config.getOrNull(SemanticsProperties.IsSensitiveData))
    }
}
