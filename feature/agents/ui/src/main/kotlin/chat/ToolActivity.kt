package com.usesecuro.feature.agents.ui.chat

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.ui.graphics.vector.ImageVector
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.ui.R

/**
 * What a tool is about, as the person reads it. Tool names are wire names (`securo__list_budgets`):
 * they map to a few translated activities, never shown as they are, with the same words and order
 * as the web (`agent-tool-activity.ts`). Tools from other servers, whose names say nothing we can
 * trust, get the generic one.
 */
internal enum class ToolActivity(
    /** While it runs: "Checking your budgets…". */
    @StringRes val working: Int,
    /** Once done, in the list of steps: "Budgets". */
    @StringRes val noun: Int,
    val icon: ImageVector,
) {
    ACCOUNTS(R.string.feature_agents_ui_activity_accounts, R.string.feature_agents_ui_step_accounts, Icons.Rounded.AccountBalance),
    TRANSACTIONS(
        R.string.feature_agents_ui_activity_transactions,
        R.string.feature_agents_ui_step_transactions,
        Icons.AutoMirrored.Rounded.ReceiptLong,
    ),
    BUDGETS(R.string.feature_agents_ui_activity_budgets, R.string.feature_agents_ui_step_budgets, Icons.Rounded.PieChart),
    CATEGORIES(R.string.feature_agents_ui_activity_categories, R.string.feature_agents_ui_step_categories, Icons.Rounded.Category),
    GOALS(R.string.feature_agents_ui_activity_goals, R.string.feature_agents_ui_step_goals, Icons.Rounded.Flag),
    PAYEES(R.string.feature_agents_ui_activity_payees, R.string.feature_agents_ui_step_payees, Icons.Rounded.Storefront),
    RULES(R.string.feature_agents_ui_activity_rules, R.string.feature_agents_ui_step_rules, Icons.AutoMirrored.Rounded.Rule),
    RECURRING(R.string.feature_agents_ui_activity_recurring, R.string.feature_agents_ui_step_recurring, Icons.Rounded.Repeat),
    ASSETS(R.string.feature_agents_ui_activity_assets, R.string.feature_agents_ui_step_assets, Icons.Rounded.Diamond),
    GROUPS(R.string.feature_agents_ui_activity_groups, R.string.feature_agents_ui_step_groups, Icons.Rounded.Workspaces),
    REPORTS(R.string.feature_agents_ui_activity_reports, R.string.feature_agents_ui_step_reports, Icons.Rounded.Insights),
    TRANSFERS(R.string.feature_agents_ui_activity_transfers, R.string.feature_agents_ui_step_transfers, Icons.Rounded.SwapHoriz),
    SEARCH(R.string.feature_agents_ui_activity_search, R.string.feature_agents_ui_step_search, Icons.Rounded.Search),
    KNOWLEDGE(
        R.string.feature_agents_ui_activity_knowledge,
        R.string.feature_agents_ui_step_knowledge,
        Icons.AutoMirrored.Rounded.MenuBook,
    ),
    PROPOSAL(R.string.feature_agents_ui_activity_proposal, R.string.feature_agents_ui_step_proposal, Icons.Rounded.EditNote),
    OTHER(R.string.feature_agents_ui_activity_other, R.string.feature_agents_ui_step_other, Icons.Rounded.Extension),
    ;

    companion object {
        // Checked in order: the first word found in the tool's name wins, so the more specific ones
        // come first (`list_asset_transactions` is about assets).
        private val BY_WORD = listOf(
            "knowledge" to KNOWLEDGE,
            "search" to SEARCH,
            "transfer" to TRANSFERS,
            "recurring" to RECURRING,
            "subscription" to RECURRING,
            "asset" to ASSETS,
            "budget" to BUDGETS,
            "goal" to GOALS,
            "payee" to PAYEES,
            "rule" to RULES,
            "categor" to CATEGORIES,
            "group" to GROUPS,
            "account" to ACCOUNTS,
            "transaction" to TRANSACTIONS,
            "aggregate" to REPORTS,
            "cash_flow" to REPORTS,
            "cashflow" to REPORTS,
            "income" to REPORTS,
            "net_worth" to REPORTS,
            "dashboard" to REPORTS,
        )

        fun of(wireName: String): ToolActivity {
            val separator = wireName.indexOf(SERVER_SEPARATOR)
            if (separator != -1 && wireName.substring(0, separator) != SECURO_SERVER) return OTHER
            val name = if (separator == -1) wireName else wireName.substring(separator + SERVER_SEPARATOR.length)
            // A proposal only previews a change, whatever it is about.
            if (name.startsWith(PROPOSAL_PREFIX)) return PROPOSAL
            return BY_WORD.firstOrNull { (word, _) -> name.contains(word) }?.second ?: OTHER
        }
    }
}

/**
 * The steps listed under an answer: saving to memory shows as its own receipt instead, as on the
 * web, so it isn't a step too.
 */
internal fun List<ToolStep>.visibleSteps(): List<ToolStep> = filterNot { it.name.isMemoryTool() }

private fun String.isMemoryTool(): Boolean = this == MEMORY_TOOL || endsWith(SERVER_SEPARATOR + MEMORY_TOOL)

private const val SECURO_SERVER = "securo"
private const val SERVER_SEPARATOR = "__"
private const val PROPOSAL_PREFIX = "propose_"
private const val MEMORY_TOOL = "remember"
