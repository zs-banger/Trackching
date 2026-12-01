# Changelog

Every version of Trackching, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/): MAJOR.MINOR.PATCH.

## [Unreleased]

## [1.2.0] - 2026-12-01

### Added
- Month in review for each tab, from that tab's Reports sheet, as in the design. Transactions: net, expenses, income and savings rate against the same days of last month, then the top 5 expenses. Events: spent and earned on events, events against everyday spending, and the top 5 events. Categories: each group and category against last month. IOUs: what you paid back and received, each payment, and each new IOU. ‹ › go to other months.
- Events and Categories now have a Reports button, with their Month in review.
- New event asks what kind it is first: One-time, Repeating or Occasional. Then it shows only that kind's fields. ‹ Kind goes back and keeps what you typed.
- An empty Repeating, Occasional or One-time box on Events has a button to add one of that kind.

### Changed
- A new version now shows as a line in Heads up instead of its own UPDATE box. Tap it for what's new, Later and Download. Dismissing it works like Later.
- Events shows all four boxes on every tab, even empty ones, and each empty box says what it's for.
- Accounts: Total balance shows how much is yours and how much you hold for others. Net worth and the account rows match the design.
- Categories matches the design: group tabs, one box per group, and each main category with its subcategories under it.
- Every bar is black with an orange outline.

### Fixed
- The keyboard and the keypad no longer cover the field you're typing in, and fields low on the screen scroll into view.
- Back links like "‹ Home" and the Settings title line up with the left edge.
- On IOUs, the first card no longer jumps when you switch tabs.

## [1.1.0] - 2026-11-30

### Added
- Settings › About › Check for updates: once a day, Trackching asks GitHub whether a newer version is out. It's on by default and sends nothing from the app. Turn it off to keep the app fully offline. Check now asks right away.
- When a new version is out, Home shows an UPDATE box with its size. What's new shows the release notes, and Later hides it until the next version.
- Download gets the new version and opens Android's installer, keeping all your data. It checks the file first: not damaged, really Trackching, signed with the same key, and newer. The first time, Android asks you to allow Trackching to install apps.
- Search and filters on Transactions: tap the filter button to search notes, categories, accounts, events or an amount, and to narrow the list to one account, category or event. They stack with the period, and Clear resets them.
- Compared with last month: Home's month totals and the Transactions flow card (on This month) show how much more or less you spent and earned than on the same days of last month, like "₱ 2,896.00 less vs Oct 1–3". Green is good news, red is not.
- Month in review, in both Reports sheets: last month on one screen, with ‹ › for other months. Income, expenses, net and savings rate against the month before, the top 5 categories, the biggest expense, the busiest day, interest earned and paid, and what was lent, borrowed and paid back on IOUs.
- Interest record, in the IOUs Reports sheet: interest earned and paid this year and all time, then month by month. Tap a month to see each one and where it came from (the bank, the card or the person).
- A screen for each category: tap one on Categories to see what you spent (or earned) on it in a period, with the change against last month, its subcategories with a donut, and the last 6 months as bars with the average. Tap a subcategory or a bar to see those transactions. Edit is now the ✎ on that screen.
- Category groups: each main expense category is Variable, Fixed or Non-monthly, so you can see how much of your spending you can change. Categories shows each group with its total and share of all spending. Pick the group when you add or edit a category. Your existing categories start as Variable, and new installs put Bills & Utilities under Fixed.
- HEADS UP on Home: the few things that need you most right now, worked out on your phone. Something overdue or due today, an account below zero or about to run low, a category or your spending well above (or below) usual, an amount that looks like a typo, last month's summary, things waiting in the check-in, and a backup reminder. Tap a line to open it. With more than 3, See all lists every one by how urgent it is. With nothing to say, the box stays hidden.
- Dismiss a heads-up with its × or a long-press, with Undo. Something due comes back the next day if it's still true; a pattern stays hidden until it changes, like a new month.

### Changed
- The app download is much smaller. Code shrinking, turned off in 1.0.1 after a launch crash, is back on with that crash fixed.

### Fixed
- If a Reminders switch is on but notifications are off for Trackching, Settings now says so, with a Turn on button. Before, the switch showed On while no reminders came.
- After a restore, reminders start right away instead of after the app's next restart.

## [1.0.3] - 2026-11-30

### Fixed
- With App lock on, coming back after a minute away no longer closes what you had open. A half-typed transaction, the open screen and a restore you started are all still there after you unlock.
- With App lock on, the Recents screen shows a blank card instead of your balances (Android 13 and newer).
- The filter button and period chip on Transactions are easier to tap.
- TalkBack says "net" before the Flow summary's amount again.

## [1.0.2] - 2026-11-30

### Changed
- Headers, tabs and filters now match the v59 design. The header icons are orange and the wordmark is bigger. Every section title is a single blue tag, and money highlights like Net in the Flow summary are orange.
- The chart icon on IOUs opens Reports with Due soon.
- On Transactions, the period moved behind the filter button at the end of the type tabs.
- The selected IOU card is blue, like every other tab.

## [1.0.1] - 2026-11-30

### Fixed
- The app no longer closes right away when it opens. Code shrinking, new in 1.0.0, is turned off.

## [1.0.0] - 2026-11-30

The first release. Everything stays on your phone: no account, no internet, no ads.

### Added
- **Transactions:** log expenses, income and transfers with a keypad, a category, an account, an optional event and a note. Edit, delete with Undo, or swipe left to delete.
- **Accounts:** cash, bank, e-wallet and credit accounts with live balances, net worth, money held for others, balance over time, reorder and archive.
- **Categories:** main categories and subcategories, most used first, with each one's share of your spending.
- **Events:** one-time, repeating and occasional events, with their spending by category and period.
- **Flow summary and reports:** this week, this month and other periods, Income vs expenses by month, quarter and year, and type tabs (All, Expenses, Income, Transfers).
- **IOUs:** money you owe, money owed to you and money you're holding, with payments, installments, due dates and a page per person.
- **Credit:** a page for each card, purchases in installments, loans, bill payments and the minimum due.
- **Repeats and check-in:** repeating transactions that wait for your OK on their due date.
- **Transfer fees and daily interest:** a fee saved with its transfer, and daily interest on a bank or e-wallet account, with the 20% tax.
- **Reminders (Android):** IOU, repeat and monthly backup reminders.
- **Backup:** back up and restore to a file you keep in Google Drive or Files, and export to CSV.
- **Privacy and security:** hide amounts with one tap, and an app lock using your fingerprint, face or screen lock.
- **Settings:** Dark, Light or System theme, the first day of the week, and Erase all data.
- **Accessibility:** TalkBack labels, amounts read in words, 48 dp tap targets, text that fits at the largest font size, and readable contrast in both themes.
