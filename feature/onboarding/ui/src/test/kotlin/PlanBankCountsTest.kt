package com.usesecuro.feature.onboarding.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * How many banks each hosted plan connects, as sold on the website and applied by the server
 * (`bankConnections` in the landing's `limits.ts`). Every language must say the same numbers.
 */
class PlanBankCountsTest {

    private val languages = File("src/main/res").listFiles { file -> file.name.startsWith("values") }
        .orEmpty()
        .map { File(it, "strings.xml") }
        .filter { it.exists() }

    @Test
    fun `Essencial connects up to 3 banks in every language`() = assertBanks("essencial", 3)

    @Test
    fun `Completo connects up to 6 banks in every language`() = assertBanks("completo", 6)

    private fun assertBanks(plan: String, expected: Int) {
        assertTrue("No translations found", languages.size > 1)
        val line = Regex("""name="feature_onboarding_ui_plan_${plan}_banks">([^<]*)<""")
        languages.forEach { file ->
            val text = line.find(file.readText())?.groupValues?.get(1).orEmpty()
            assertEquals(
                "${file.parentFile?.name}: $text",
                listOf(expected),
                Regex("""\d+""").findAll(text).map { it.value.toInt() }.toList(),
            )
        }
    }
}
