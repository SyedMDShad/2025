# NESCO Balance (বিদ্যুৎ ব্যালেন্স)

Elder-friendly Android app: two big buttons, one per prepaid meter. Tap a button and
the app opens the public NESCO prepaid panel in a hidden WebView, fills the consumer
number, reads the balance and shows it in large Bengali digits. No typing, no login.

- Meters are listed in `MainActivity.java` (`METERS`).
- Page-reading scripts live in `app/src/main/assets/` (`read.js`, `submit.js`). If NESCO
  changes its site, these are the files to adjust.
- GitHub Actions builds the APK and attaches it to a Release on every push to `main`.
