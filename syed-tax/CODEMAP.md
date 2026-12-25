# Tax & Money: code map

Read this first, then open only the file and function you need (`grep -n "fun Name"`). Do not read the whole app.

- App: `Tax & Money`, package `bd.shad.tax`, branch `tax`, folder `syed-tax/`, version 1.2.
- Host part `bd/shad/tax`; parts joined Dec 25 2026: loanbook, gold, bazar, movein. Each part keeps its own package, colours, tabs and data.

## Build and release
1. Change the code. For a new version set `versionName` in `syed-tax/app/build.gradle.kts` AND the release `name:` in `.github/workflows/syed-tax.yml` to the same short number (1.1, 1.2 ... 1.9, 2.0).
2. Write short notes in `syed-tax/release-notes.md` (the Store shows them).
3. Push to branch `tax`: unit tests, signed APK, release `tax-build-<run number>`, then the Store list is rebuilt. The run number is the inner version code. Put `[no release]` in the commit message to only build.
4. Same signing key always (draft release `tax-signing-key`): never make a new one, or updates stop installing.

## Where the parts are joined
- `tax/Hub.kt`: the row of doors on the first page (`AppDoors`) and the "bring your old records" card (`OldAppsCard`).
- `tax/Updater.kt`: the only updater. In the other parts `Updater.kt` is one line that points here.
- `AndroidManifest.xml`: one block per part (its MainActivity, receivers, services).
- `res/values/guests.xml`, `res/values-night/guests.xml`: themes of the joined parts.

## Data (never lose it)
- Host: `files/data`, `files/photos`, `files/backups`, settings `settings`, exactly as before the join.
- Joined part X: `files/X/...` and settings `X_settings`.
- Backup marks like `"app": "SYED ..."` inside the JSON must stay: old backup files are recognised by them.

## Old apps' data
- `movein/MoveIn.kt` + `HostApp.kt` (the list): on the first page it opens "Old apps" when an old app is on the phone, copies its files to `files/<id>/` and settings to `<id>_<name>`, reloads that part (`Repo.reload`), then offers to remove the old app. The old app needs its last build, which has `HandOver` and answers only this package with this signing key.
- Kit and how it works: `/mnt/project-files/merge-kit/README.md`. The backup files in each part's Settings still work too.

## Traps
- Gold keeps its own look and its BAJUS rate source (`gold/Rates.kt`, GoldR.org) as the user chose.
- Bazar prices come from branch `bazar-data`, filled by `bazar-prices.yml` on branch 2025. That workflow belongs to the price data, not to an app: keep it, and what it reads, when old branches are cleaned.
- `app/src/main/assets/items.json` is made from `bazar-items/*.txt`: `python3 tools/make_items.py bazar-items app/src/main/assets/items.json` (run in `syed-tax`).
- Settings names collide between parts, so each joined part has its own settings file; bazar's price file is `files/bazar/prices.json`.
- `MainActivity.kt` of the host package must not be renamed: icons on the phone point to it.


## Files

### bd/shad/tax
- `Calc.kt`: TaxInput, SlabLine, TaxResult, TaxCalc
- `CalcScreen.kt`: edit, CalcScreen, HeroCard, HeroStat, StepRow, AmountField, Stepper, StepBtn, PdfDialog
- `Fmt.kt`: Fmt
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, Segmented, GlassField, SettingRow, LimeSwitch, GlassDialog
- `HostApp.kt`: HostApp
- `Hub.kt`: Door, AppDoors, OldAppsCard
- `MainActivity.kt`: MainActivity, Tab, Page, App, TabBar, TabBarSpace
- `Pdf.kt`: Pdf
- `Rates.kt`: Slab, SurchargeSlab, Category, RateTable, BuiltIn
- `RatesScreen.kt`: RatesScreen, KV, SlabEdit, SurEdit, num, rate, EditRatesScreen, MoneyBox, nextAy, nextIncomeYear
- `SavedScreen.kt`: SavedScreen, SavedCard
- `SettingsScreen.kt`: SettingsScreen
- `Store.kt`: SavedCalc, Repo
- `Theme.kt`: isDark, TaxTheme
- `Updater.kt`: AppRelease, Updater, UpdateResult, UpdateState

### bd/shad/loanbook
- `Export.kt`: Export
- `Fmt.kt`: Fmt
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, Avatar, SmallNote, GlassChip, Segmented, GlassField, SettingRow, CopperSwitch, GlassDialog
- `HomeScreen.kt`: HomeScreen, QuickAdd, LoanRow, StatusPill
- `ListScreens.kt`: matches, SearchBox, PeopleScreen, NetText, LoansScreen
- `LoanScreens.kt`: LoanScreen, InfoLine, PaymentDialog, DateField, EditLoanScreen
- `MainActivity.kt`: MainActivity, Tab, Page, Nav, App, TabBar, TabBarSpace
- `Model.kt`: newId, Kind, Person, Payment, Loan, Totals, Ledger, LedgerClock
- `PersonScreens.kt`: PersonScreen, EditPersonScreen, ConfirmDialog
- `Reminders.kt`: Reminders, ReminderReceiver, BootReceiver
- `SettingsScreen.kt`: hourText, SettingsScreen
- `Store.kt`: Repo, Prefs
- `Theme.kt`: isDark, LoanTheme
- `Updater.kt`: 

### bd/shad/gold
- `Alerts.kt`: Alerts, RateWorker
- `CalcScreen.kt`: CalcScreen, DarkLine
- `ChartScreen.kt`: Pt, ChartScreen, Legend, LineChart
- `Fmt.kt`: Fmt, Bangla
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, Segmented, GlassField, SettingRow, GoldSwitch, GlassDialog, ChangeTag
- `JewelScreens.kt`: JewelListScreen, JewelEditScreen, utcDay
- `MainActivity.kt`: MainActivity, Tab, Page, App, TabBar, TabBarSpace
- `Model.kt`: Units, Bill, Metal, Grade, RateSet, Premium, Spot, Jewel, HistPoint, Day, objects
- `Rates.kt`: Net, DayRate, GoldR, Intl
- `RatesScreen.kt`: RatesScreen, HeroCard, PriceRow, InfoLine
- `SettingsScreen.kt`: SettingsScreen, AlertsScreen
- `Store.kt`: Repo, Prefs
- `Theme.kt`: isDark, GoldTheme
- `Updater.kt`: 

### bd/shad/bazar
- `Catalog.kt`: Category, Item, Catalog
- `Common.kt`: Toaster, TopBar, Field, DateDialog, ConfirmDialog, ProgressRing, rememberVoice, qtyText, qtyChoices, qtyStep, defaultQty, lineEstimate, listEstimate, listTitle, priceText, sourceColor, PriceLine
- `Export.kt`: Export
- `History.kt`: Period, Span, Spend
- `HistoryScreen.kt`: HistoryScreen, Hero, Bars, Breakdown, ByProfile, TopItems
- `ItemScreen.kt`: ItemScreen, AddPriceDialog
- `ItemSheet.kt`: ItemSheet, PriceBox, rangeNote
- `Lang.kt`: Lang, t, digits, parseNum, Fmt, Clock, Units
- `ListsScreen.kt`: ListsScreen, CartView, InfoButton, LineRow, TotalCard, SavedLists, ListCard, ListDetailScreen, CheckRow, BoughtDialog, LineQtyDialog, FreeLineDialogHost, EditListDialog, ExportDialog, FindItemDialog
- `MainActivity.kt`: Screen, Nav, MainActivity, App, ToastHost, CartBar, TabBar
- `MarketScreen.kt`: refreshPrices, MarketScreen, FreshnessLine, SearchBox, StapleCard, ItemCard, AreaDialog
- `Model.kt`: newId, Area, Profile, ListItem, ShopList, PriceEntry
- `Pictures.kt`: itemEmoji
- `Prices.kt`: ShopPrice, AreaPrice, SourceInfo, RangeFrom, PriceRange, Prices
- `Repo.kt`: Repo
- `SettingsScreen.kt`: SettingsScreen, RowHead, LinkRow, AreasScreen, ProfilesScreen, SourcesScreen
- `Theme.kt`: Palette, C, tintIndex, catTint, Type, BazarTheme, press, Panel, Chip, Segmented, PrimaryButton, SoftButton, RoundIcon, Tag, SectionHeader, Muted, EmptyState, RollingText, Thumb, Dot, Hairline, Credit ...
- `Updater.kt`: 

### bd/shad/movein
- `MoveIn.kt`: Old, MoveIn, MoveActivity
