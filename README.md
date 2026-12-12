# Spend

A simple Android app to track daily spending in ₹, see monthly totals by category, and get suggestions based on your own spending.

- **Today:** add expenses (amount, category, note, date, UPI/Cash/Card), edit or delete with undo.
- **Month:** total, daily average, change vs the same days last month, day-by-day chart, category breakdown.
- **Tips:** budget pace, month-end estimate, rising categories, small spends, food delivery, no-spend days.
- **Settings:** monthly budget, export as CSV.

Data stays on the phone (app-private JSON file). No internet permission.

## Install

Download the latest `Spend-*.apk` from **Releases**, open it on your phone and allow "Install unknown apps" for your browser or file manager when asked.

## Build

Every push to `main` builds a signed release APK with GitHub Actions (Kotlin, Jetpack Compose, minSdk 26).
