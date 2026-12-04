# Securo for Android — User Guide

A walkthrough of the app's main features and how to use them. This app is a
client for a self-hosted [Securo](https://github.com/securo-finance/securo)
server — it shows and edits the data on **your** server.

---

## Getting started

### Connect to your server

On first launch you're asked for your **server address** (e.g.
`https://finance.example.com`). The app connects only over **HTTPS**. If your
server uses a certificate from a certificate authority installed on your phone,
it's trusted automatically; you can also attach a **client certificate** (from
the Android KeyChain or a PKCS12 file) if your server requires one.

### Sign in

Enter your email and password. If your account has **two-step verification**,
you'll be asked for your 6-digit code. After signing in you can optionally turn
on **fingerprint sign-in** so you don't have to type your password again.

Once you're in, the app works **offline** — browse and edit without a
connection, and your changes sync automatically when you're back online.

---

## Finding your way around

Four sections sit in a floating bar at the bottom:

- **Dashboard** — your financial overview.
- **Accounts** — transactions and account balances.
- **Budgets** — spending against your budgets.
- **Setup** — everything else (assets, reports, goals, rules, import, …).

Your **profile avatar** (top-right of each section) opens **Preferences**.
Re-tapping a section returns it to the top.

---

## Dashboard

Your month at a glance. Swipe left/right (or use the month strip) to change month.

- **Summary card** — opens collapsed, showing your **total balance** and
  **savings rate**. **Tap the card** to expand it for the full picture: income
  and expenses (with change vs. last month), cash vs. investments, assets value,
  and a spending projection for the current month. Tap again to collapse. A month
  with no transactions opens expanded.
- **Spending by category** — a donut of where your money went, with the top
  categories listed below.
- **Budgets card** — how much you've spent in budgeted categories this month
  (shown when the month has budgets).
- **Calendar tab** — a month calendar marking days with income and spending.

If a transaction is **uncategorized**, the Dashboard surfaces it so you can
assign a category right there.

---

## Accounts

Two tabs: **Transactions** and **Accounts**. Swipe between them.

### Transactions

- The list is grouped by day for the selected month; swipe to change month, or
  tap **This month** to jump back.
- **Search** (top-bar icon) searches every transaction on the device.
- **Filter** by account, category and more using the chips.
- **Tap a transaction** to edit it: amount, account, category, payee, date,
  notes, and options (reminders, paid/reviewed flags, attachments).
  - **Payee** — pick one, create a new one from the search, or **tap the pencil**
    to rename an existing payee inline.
  - **Attachments** — add receipts or PDFs; tap **Preview** to view one (files
    are only downloaded and rendered when you ask).
  - **Split** a transaction across categories, or across a **group** (shared
    expenses).
  - Turn a transaction into a **recurring** bill, or create a **rule** from it.
- **Select mode** — long-press a row to select several, then set a category, add
  tags, add to a group, link a transfer, **export to CSV**, or delete. (The app
  warns before saving an unencrypted CSV.)
- **New transaction** — the **+** button.

### Accounts

Every account with its current balance, grouped, plus your **net worth** (assets
minus debts). Credit cards show their due dates. Tap an account for its detail
and statement; tap **Add account** to create one.

---

## Budgets

Set a spending limit per category for the month. Each budget shows a progress bar
that turns **amber at 80%** and **red at 100%**. You can **copy** budgets to the
next month (or in from an earlier month), and opt into budget **alerts**.

---

## Setup

A hub of everything else, grouped:

### Analysis

- **Reports** — net worth, income vs. expenses, cash flow, and a "money map" of
  where money moves. Pick a period and accounts.
- **Assets** — your holdings and portfolio. Market-priced holdings value
  automatically; use **Refresh all prices** to re-quote them. A holding whose
  provider has stopped updating shows a **"Not updating"** badge. Import holdings
  from CSV, and show/hide archived ones.

### Planning

- **Goals** — savings targets with progress.
- **Recurring** — scheduled bills and income, with a calendar view and a
  **Generate now** action.

### Organize

- **Categories** — with icons and colors (including emoji icons).
- **Payees** — who you pay / receive from.
- **Groups** — shared expenses; split transactions between members and **settle up**.
- **Rules** — auto-categorization. Create rules that match description, amount,
  the bank's own category and more, and apply them across your transactions.
  Import rule packs.
- **Import** — bring in a bank statement (**CSV, OFX, QFX, QIF or CAMT**). Pick a
  file, review the detected rows (rules and duplicate detection applied), then
  add them to an account.
- **Bank connections** — if your server's administrator has set up a bank
  provider, connect an account for automatic sync.

---

## Preferences & privacy

Open from the profile avatar. Highlights:

- **Appearance** — theme (light/dark/system), dynamic color, workspace accent.
- **Privacy**
  - **Hide amounts** — masks every amount for over-the-shoulder privacy.
  - **Mask server domain** — hides your server's address in Preferences (useful
    for screenshots or screen-sharing); the sign-in screen still shows it.
  - **Show ticker logos** — off stops loading asset logos from the market data
    provider (which would reveal what you hold).
  - **Allow screenshots** — off by default: screen-capture protection (`FLAG_SECURE`)
    keeps balances out of screenshots, recordings and the recent apps list.
- **Security** — fingerprint sign-in, change password, two-step verification.
  Sensitive changes ask you to confirm your identity (biometric or device PIN).
- **Attachments** — enable/disable and set a maximum upload size.
- **Data** — cache retention, **export a backup** (optionally AES-256 encrypted),
  and **clear cached data**.
- **Workspaces** — switch between workspaces if you belong to more than one.

---

## Good to know

- **Offline-first** — everything you do offline is queued and syncs when you
  reconnect; a periodic sync also runs in the background.
- **Multi-currency** — amounts show in each account's currency and convert to
  your main currency for totals.
- **Languages** — the app follows your phone's language across 18 locales,
  including right-to-left (Hebrew). You can also set a per-app language in
  Android settings.
- **Accessibility** — respects your font and display size; charts and amounts
  carry content descriptions.
