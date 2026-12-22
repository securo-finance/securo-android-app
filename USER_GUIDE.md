# Securo for Android — User Guide

A walkthrough of the app's main features and how to use them. The app
shows and edits the data in your [Securo](https://github.com/securo-finance/securo) account,
on the hosted version or on a server you run yourself.

---

## Getting started

### Choose where your Securo is

The first screen offers both ways in:

- **Hosted Securo** — tap **Sign in to Securo** (or **I already have an account**, in the Google Play
  version) and use the same email and password as on [usesecuro.com](https://www.usesecuro.com).
  There is nothing to set up.
- **Your own server** — tap **Use my own server** and enter its address.

### Connect to your own server

Enter your **server address** (e.g. `https://finance.example.com`). The app connects only over **HTTPS**. If your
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

Four sections, each named after a task, sit in a floating bar at the bottom (a side rail on
tablets and other wide screens):

- **Home** — your month at a glance.
- **Transactions** — every transaction, with search and filters.
- **Plan** — budgets, recurring bills and income, goals, and invoices.
- **Wealth** — accounts, assets, reports and groups.

Each section keeps its own place while you visit another one. Tapping the section you're on takes
it back to its first screen, and on that screen back to the top.

The **profile avatar** (on Home, the Securo mark) at the top-left opens **Preferences**. Beside the
title are the **eye** that hides amounts, **search** (Home and Transactions) and the **bell** with
your notifications.

The **+** button at the bottom-right opens each section's actions (a new transaction, budget, goal,
…) and the **Agent**.

---

## Home

Your month at a glance. Swipe left or right, or tap a month in the strip, to change month. The strip
slides away while you read down and comes back as soon as you scroll up.

- **Shortcuts** — a new expense, income or transfer, or a search, one tap away.
- **Summary** — opens collapsed with your **total balance** and **savings rate**. Tap it for income
  and expenses (with the change vs. last month), cash vs. investments, assets, and a spending
  projection for the current month.
- **Needs attention** — uncategorized transactions, a bank connection that stopped syncing, and
  other things to fix, each a tap away.
- **Period Transactions** — the latest transactions of the month; **View all** opens the list.
- **Spending by category** — a donut of where your money went, with the top categories below.
- **Budgets**, **Coming up this month** (bills and income still due) and **Credit cards** (what's
  due and when), when you have them.
- **Calendar** tab — a month calendar marking the days with income and spending.

---

## Transactions

The month's transactions, grouped by day. Swipe or use the month strip to change month.

- **Search** (top bar) searches every transaction on the device, and your server for older ones.
- **Filters** — **Unreviewed**, accounts, categories, and more behind the filter button.
- **Swipe a row** toward the start to **delete** it (with **Undo** for a few seconds, wherever you
  go next), or toward the end to mark it **reviewed**.
- **Tap a transaction** to edit it: description, amount, account, category, payee, date, notes and
  more.
  - **Calculator** — the calculator button in an amount field does the sum for you.
  - **Payee** — pick one, or create a new one from the search.
  - **Attachments** — add receipts or PDFs; **Read receipt** fills the form from a photo of one
    (when your server offers it). Tap **Preview** to view a file; files are only downloaded and
    shown when you ask.
  - **Split** a transaction across categories, or across a **group** (shared expenses).
  - Turn a transaction into a **recurring** bill, or create a **rule** from it.
- **Select mode** — long-press a row to select several (their total shows at the top), then set a
  category, add tags, add to a group, link a transfer, **export to CSV**, or delete. The app warns
  before saving an unencrypted CSV.
- **New transaction** — the **+** button, or a shortcut on Home.

---

## Plan

Tabs in the order of a weekly review. Swipe between them or tap one.

- **Budgets** — a spending limit per category for the month. Each shows a progress bar that turns
  **amber at 80%** and **red at 100%**, and how much a day keeps you within it. **Spending without a
  budget** lists categories you can set one for with a tap. **Budget options** copy budgets to the
  next month (or in from an earlier one) and **suggest budgets** from your average spending.
- **Recurring** — scheduled bills and income, with a calendar, recent price changes and a
  **Generate now** action.
- **Goals** — savings targets with progress, by status (**Active**, **Completed**, **Paused**,
  **Archived**). Pausing, completing or archiving a goal says where it went, with **Undo**.
- **Invoices** — in business workspaces: invoices, clients and statements.

---

## Wealth

What you have and where it is.

- **In accounts, after debts** — your net balance, and the change since last month.
- **Accounts** — every account with its balance. Tap one for its detail and statement; the **+**
  button adds an account. Credit cards show their due dates.
- **Assets** — your holdings and portfolio. Market-priced holdings value automatically; **Refresh
  all prices** re-quotes them. A holding whose provider stopped updating shows a **"Not updating"**
  badge. Import holdings from CSV. Archiving a holding in its editor says where it went, with
  **Undo**; show archived ones from the list.
- **Reports** — net worth, income vs. expenses, cash flow, and a "money map" of where money moves.
  Pick a period and accounts.
- **Groups** — shared expenses; split transactions between members and **settle up**.

---

## Agent

Chat with Securo's AI agent about your money (on your own server: Securo 0.25 or newer, with an
agent set up). Open it from the **+** button (on tablets, from the rail).

- Ask in your own words, or by **voice** when your server allows it.
- Attach a **photo** or a **PDF** (a receipt, a statement).
- Answers can include **charts**. When the agent proposes a change (a new transaction, a category),
  you review it and approve it yourself.
- Your conversations are kept; the history is one tap away in the chat.

---

## Notifications

The **bell** opens what your server tells you: bank syncs, bills, budgets and groups. The phone
shows them as notifications too (Preferences › Notifications). On servers older than 0.23, the app
sends its own **budget alerts** at 80% and 100%. Tapping a notification opens the place it's about.

---

## Quick entry

- **Launcher shortcuts** — long-press the app icon for **New expense**, **New income**, **New
  transfer** and **Search transactions**. Drag one to your home screen to keep it there.
- **Quick Settings tile** — add **New expense** to your Quick Settings panel.

They open over Home, so Back takes you to Home. In a workspace where you can only view, only
Search is offered.

---

## Preferences & privacy

Open from the profile avatar. Each group opens its own screen:

- **Account** — your workspace, main currency, server, sign out.
- **Organize** — **categories** (with icons and colors, including emoji), **payees**, **rules**
  (auto-categorization by description, amount, the bank's own category and more; import rule
  packs), **import** (a bank statement in **CSV, OFX, QFX, QIF or CAMT**: pick a file, review the
  detected rows with rules and duplicate detection applied, then add them to an account) and **bank
  connections** (when your server's administrator has set up a bank provider).
- **Appearance** — theme (light, dark or system), colors from your wallpaper, workspace accent.
- **Privacy**
  - **Hide amounts** — masks every amount for over-the-shoulder privacy (also the eye in each
    section's bar).
  - **Mask server domain** — hides your server's address in Preferences (useful for screenshots or
    screen-sharing); the sign-in screen still shows it.
  - **Show ticker logos** — off stops loading asset logos from the market data provider (which
    would reveal what you hold).
  - **Allow screenshots** — off by default: screen-capture protection (`FLAG_SECURE`) keeps
    balances out of screenshots and recordings. The recent apps preview stays blank either way
    (Android 13 and newer).
- **Security** — fingerprint sign-in, change password, two-step verification. Sensitive changes
  ask you to confirm your identity (biometric or device PIN).
- **Transactions** — taxes and fees, and attachments (on or off, and a maximum upload size).
- **Data** — the offline copy (cache retention), **export a backup** (optionally AES-256
  encrypted), and **clear cached data**.
- **Notifications** — which notifications the phone shows, and budget alerts.

**Workspaces**: Account › your workspace lists every workspace you belong to, with your role in
each. Each one you open stays on the phone, so you can switch between them offline.

---

## Good to know

- **Offline-first** — everything you do offline is queued and syncs when you reconnect; a periodic
  sync also runs in the background.
- **Multi-currency** — amounts show in each account's currency and convert to your main currency
  for totals.
- **Languages** — the app follows your phone's language across 18 languages plus English,
  including right-to-left (Hebrew). You can also set a per-app language in Android settings.
- **Tablets and foldables** — the section bar becomes a side rail, Home's cards sit in two columns,
  and lists become grids.
- **Accessibility** — respects your font and display size; charts and amounts carry content
  descriptions.
