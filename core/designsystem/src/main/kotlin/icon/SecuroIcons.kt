package com.usesecuro.core.designsystem.icon

import androidx.annotation.DrawableRes
import com.usesecuro.core.designsystem.R

/** Material Symbols Rounded used across the app, as vector drawables. */
object SecuroIcons {
    @DrawableRes val Dashboard = R.drawable.core_designsystem_ic_dashboard
    @DrawableRes val Transactions = R.drawable.core_designsystem_ic_transactions
    @DrawableRes val Accounts = R.drawable.core_designsystem_ic_accounts
    @DrawableRes val Budgets = R.drawable.core_designsystem_ic_budgets

    /**
     * Outlined twins of the section icons: a section in the bar shows its outline while another is
     * selected and fills in when it's picked (Transactions' arrows have no fill, so they stay).
     */
    @DrawableRes val DashboardOutlined = R.drawable.core_designsystem_ic_dashboard_outlined
    @DrawableRes val AccountsOutlined = R.drawable.core_designsystem_ic_accounts_outlined
    @DrawableRes val BudgetsOutlined = R.drawable.core_designsystem_ic_budgets_outlined
    @DrawableRes val Add = R.drawable.core_designsystem_ic_add
    @DrawableRes val Repeat = R.drawable.core_designsystem_ic_repeat
    @DrawableRes val More = R.drawable.core_designsystem_ic_more
    @DrawableRes val Reports = R.drawable.core_designsystem_ic_reports

    /**
     * Sliders: the old Setup section, and the same shape as the filter glyph (`Tune`). Never a
     * settings action: settings are the gear (`Icons.Rounded.Settings`, `Preferences`).
     */
    @DrawableRes val Setup = R.drawable.core_designsystem_ic_settings

    /** Gear: preferences and profile. */
    @DrawableRes val Preferences = R.drawable.core_designsystem_ic_preferences
    @DrawableRes val Goals = R.drawable.core_designsystem_ic_goals
    @DrawableRes val Categories = R.drawable.core_designsystem_ic_categories
    @DrawableRes val Payees = R.drawable.core_designsystem_ic_payees
    @DrawableRes val Groups = R.drawable.core_designsystem_ic_groups
    @DrawableRes val Rules = R.drawable.core_designsystem_ic_rules
    /** A gem: things of value you own. Never Home's house, which read as "go Home" on Wealth. */
    @DrawableRes val Assets = R.drawable.core_designsystem_ic_assets

    /**
     * A page with an up arrow: bringing a file in (statements, buys and sells, rules). Every import
     * uses it, so the same action never shows two glyphs; saving a file out is `Icons.Rounded.Download`.
     */
    @DrawableRes val Import = R.drawable.core_designsystem_ic_import

    /** A bank building: bank connections. */
    @DrawableRes val Bank = R.drawable.core_designsystem_ic_bank

    /** A long receipt: invoices. */
    @DrawableRes val Invoices = R.drawable.core_designsystem_ic_invoices
}
