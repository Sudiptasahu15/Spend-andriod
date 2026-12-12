# SmartSpend

A simple Android app to track daily spending in ₹, see monthly totals by category, and get suggestions based on your own spending.

- **Today:** add expenses (amount, category, note, date, UPI/Cash/Card), edit or delete with undo.
- **Month:** total, daily average, change vs the same days last month, day-by-day chart, category breakdown.
- **Tips:** budget pace, month-end estimate, rising categories, small spends, food delivery, no-spend days.
- **SMS import:** with permission, reads bank and UPI debit SMS on the phone (from the start of last month), guesses merchant and category, and asks you to confirm before adding. Duplicate bank + UPI messages for one payment are merged.
- **Settings:** monthly budget, SMS import, export as CSV.

Data stays on the phone (app-private JSON file). The app has no internet permission, so SMS contents never leave the device.

## Install

Download the latest `SmartSpend-*.apk` from **Releases**, open it on your phone and allow "Install unknown apps" for your browser or file manager when asked.

## Build

Every push to `main` builds a signed release APK with GitHub Actions (Kotlin, Jetpack Compose, minSdk 26).
