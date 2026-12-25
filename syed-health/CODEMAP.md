# Health: code map

Read this first, then open only the file and function you need (`grep -n "fun Name"`). Do not read the whole app.

- App: `Health`, package `bd.shad.health`, branch `health`, folder `syed-health/`, version 1.2.
- Host part `bd/shad/health`; parts joined Dec 25 2026: sleep, kitchen, movein. Each part keeps its own package, colours, tabs and data.

## Build and release
1. Change the code. For a new version set `versionName` in `syed-health/app/build.gradle.kts` AND the release `name:` in `.github/workflows/syed-health.yml` to the same short number (1.1, 1.2 ... 1.9, 2.0).
2. Write short notes in `syed-health/release-notes.md` (the Store shows them).
3. Push to branch `health`: unit tests, signed APK, release `health-build-<run number>`, then the Store list is rebuilt. The run number is the inner version code. Put `[no release]` in the commit message to only build.
4. Same signing key always (draft release `health-signing-key`): never make a new one, or updates stop installing.

## Where the parts are joined
- `health/Hub.kt`: the row of doors on the first page (`AppDoors`) and the "bring your old records" card (`OldAppsCard`).
- `health/Updater.kt`: the only updater. In the other parts `Updater.kt` is one line that points here.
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
- Sleep restore only adds nights. Kitchen restore replaces, after keeping `before-restore-*.json`.
- Notification ids and channels of the three parts must stay different (Health 7001+, Sleep 7, Kitchen 5000+).
- Medicine alarms: `health/Alarms.kt`; never change its actions or channel ids, alarms already set use them.


## Files

### bd/shad/health
- `AlarmActivity.kt`: AlarmActivity, AlarmPage
- `Alarms.kt`: Ring, Alarms, Notes, unitWord, doseText, AlarmReceiver, ActionReceiver, BootReceiver, AlarmService
- `Backup.kt`: Backup, BackupScreen
- `Charts.kt`: Series, LineChart
- `DoctorScreens.kt`: DoctorsScreen, DoctorDetailScreen, DoctorEditScreen
- `EyeTest.kt`: eyeText, EyeStep, EyeTestScreen, EyeLine, EyeRun
- `FamilyScreens.kt`: FamilyScreen, PersonDetailScreen, QuickTile, PersonEditScreen, readingName, readingIcon, readingValue, readingColor, ReadingsScreen, ReadingDialog, VisitEditScreen, RecordEditScreen, PhotoStrip, AddPhotoTile, PhotoViewer
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, LetterBubble, SmallNote, GlassChip, AccentSwitch, StatusDot, Badge, groupShape, GroupRow, ListRow, EmptyCard, Field ...
- `HostApp.kt`: HostApp
- `Hub.kt`: Door, AppDoors, OldAppsCard
- `InfoScreens.kt`: InfoScreen, InfoNote, InfoDetailScreen, InfoSection
- `MainActivity.kt`: Tab, Page, ReadingDraft, AppState, MainActivity, Root, PageHost, PageColumn, TabBar, TabBarSpace, BottomSpace
- `MedInfo.kt`: MedInfo
- `MedScreens.kt`: MedsScreen, MedRow, medPlan, MedDetailScreen, daysLeft, StockDialog, MedEditScreen, oftenName, DoseHistoryScreen
- `Model.kt`: newId, Person, Med, DoseLog, Reading, Visit, Record, Doctor, EyeResult, HealthData, Json
- `Perms.kt`: Perms
- `Photos.kt`: Photos, PhotoImage
- `Pickers.kt`: TimePickDialog, DatePickDialog, DateTimePick
- `Schedule.kt`: Dose, DoseState, Schedule
- `SetupScreens.kt`: WelcomeScreen, PermRows, PermRow, AlarmCheckScreen, MoreScreen, SettingsScreen, textSizeName
- `Store.kt`: Store, round2, num, Fmt, personColor
- `Theme.kt`: isDark, HealthTheme
- `TodayScreen.kt`: rememberNow, stateColor, stateText, TodayScreen, ProgressRing, DoseRow, TakenButton
- `Updater.kt`: AppRelease, Updater, UpdateResult, UpdateState

### bd/shad/sleep
- `Charts.kt`: axisColor, TinyLabel, GoalRing, NightTimeline, DayBars, WindowChart, LevelGlow
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, AccentSwitch, groupShape, GroupRow, DevCredit
- `MainActivity.kt`: Tab, EditTarget, AppState, MainActivity, Root, TabBar, TabBarSpace
- `NightScreens.kt`: NightScreen, DangerButton, TimeBlock, ClipRow, HistoryScreen, TrendsScreen, BigStat
- `Perms.kt`: Perms
- `Player.kt`: ClipPlayer
- `SetupScreens.kt`: WelcomeScreen, Feature, PermissionRows, PermRow, SettingsScreen, EditTimesDialog, TimeEditRow, PickBox, BackupCard
- `SleepService.kt`: Live, SleepService, ClipFiles
- `Snore.kt`: SoundEvent, Biquad, SnoreDetector, ClipInfo, SnoreEngine, TestSound, wavBytes
- `Store.kt`: Clip, Night, Store, Fmt
- `Theme.kt`: isDark, SleepTheme
- `TonightScreens.kt`: dayKey, lastDays, StatPill, TonightScreen, SleepingScreen, TextLink, GlassDialog
- `Transfer.kt`: Transfer
- `Updater.kt`: 

### bd/shad/kitchen
- `Bn.kt`: Bn
- `FoodFacts.kt`: Product, FoodFacts
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, Segmented, GlassField, SettingRow, KSwitch, GlassDialog, StatusPill, color, Stepper, EmptyState
- `Halal.kt`: HalalStatus, Finding, Verdict, HalalDb, HalalCheck
- `HalalScreen.kt`: HalalUi, HalalScreen, BigAction, ResultCard, FindingRow, Disclaimer, ENumbersScreen
- `Ingredients.kt`: Ingredients
- `Lang.kt`: L
- `Lens.kt`: Lens
- `MainActivity.kt`: MainActivity, KTab, Page, App, TabBar, TabBarSpace
- `Model.kt`: newId, Recipe, ShopItem, HalalRecord, KTimer, JSONArray, optStringOrNull, Fmt
- `Photos.kt`: Photos, PhotoImage
- `RecipeEditScreen.kt`: RecipeEditScreen
- `RecipesScreen.kt`: categoryIcon, matches, RecipesScreen, TodayPick, HeroTag, RecipeThumb, RecipeRow, RecipeDetailScreen, Toast, InfoTile, TickCircle, TimerChip
- `SettingsScreen.kt`: SettingsScreen
- `ShoppingScreen.kt`: ShoppingScreen, ShopRow
- `Starters.kt`: Starters
- `Store.kt`: Repo, Prefs
- `Theme.kt`: isDark, KitchenTheme
- `TimerScreen.kt`: TimerScreen, TimerCard
- `Timers.kt`: Timers, TimerReceiver
- `Transfer.kt`: Transfer
- `Updater.kt`: 

### bd/shad/movein
- `MoveIn.kt`: Old, MoveIn, MoveActivity
