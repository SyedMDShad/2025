# Home Build: code map

Read this first, then open only the file and function you need (`grep -n "fun Name"`). Do not read the whole app.

- App: `Home Build`, package `bd.shad.build`, branch `build`, folder `syed-build/`, version 1.2.
- Host part `bd/shad/build`; parts joined Dec 25 2026: floorplan, moving, movein. Each part keeps its own package, colours, tabs and data.

## Build and release
1. Change the code. For a new version set `versionName` in `syed-build/app/build.gradle.kts` AND the release `name:` in `.github/workflows/syed-build.yml` to the same short number (1.1, 1.2 ... 1.9, 2.0).
2. Write short notes in `syed-build/release-notes.md` (the Store shows them).
3. Push to branch `build`: unit tests, signed APK, release `build-build-<run number>`, then the Store list is rebuilt. The run number is the inner version code. Put `[no release]` in the commit message to only build.
4. Same signing key always (draft release `build-signing-key`): never make a new one, or updates stop installing.

## Where the parts are joined
- `build/Hub.kt`: the row of doors on the first page (`AppDoors`) and the "bring your old records" card (`OldAppsCard`).
- `build/Updater.kt`: the only updater. In the other parts `Updater.kt` is one line that points here.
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
- Floor plan restore adds and replaces by id; Moving and Build restore replace everything (Moving keeps a `before-restore-*.json`).


## Files

### bd/shad/build
- `Calc.kt`: Fmt, Feet, Day, Rates, Line, CalcResult, Calc
- `CalcScreens.kt`: Form, FField, FSwitch, Gap, FieldLabel, CalcScreen, ResultCard, PaintCalc, TileSize, TilesCalc, MaterialCalc, BrickCalc, ConcreteCalc, PlasterCalc, RodCalc, SavedEstimates, kindIcon
- `DesignScreens.kt`: snapHalf, DesignScreen, newPlan, DragMode, PlanEditorScreen, zoom, AddTile, ItemEditor
- `Export.kt`: Export
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, Segmented, GlassField, SettingRow, BuildSwitch, GlassDialog, StatTile, EmptyState, ResultRow, RoundAddButton ...
- `HomeScreen.kt`: HomeScreen, ToolDef, safeName, ToolTile, ProjectPicker, ProjectEditScreen, ConfirmDialog
- `HostApp.kt`: HostApp
- `Hub.kt`: Door, AppDoors, OldAppsCard
- `LabourScreens.kt`: LabourNav, LabourScreen, shortRole, AttendPicker, WorkerEditScreen, WorkerScreen
- `LogScreens.kt`: pickDate, categoryIcon, LogScreen, LogRow, LogEditScreen, PhotoViewer
- `MainActivity.kt`: MainActivity, Tab, Page, Nav, App, TabBar, TabBarSpace
- `Model.kt`: newId, objects, strings, Project, Estimate, LogEntry, Worker, Attend, Payment, Kind, PlanItem, Plan, nz, AllData, Totals, Sums
- `Photos.kt`: Photos, PhotoThumb
- `PlanDraw.kt`: PlanDraw
- `SettingsScreen.kt`: SettingsScreen, RateField
- `Store.kt`: Repo, Prefs
- `Theme.kt`: isDark, BuildTheme
- `Updater.kt`: AppRelease, Updater, UpdateResult, UpdateState

### bd/shad/floorplan
- `Common.kt`: Gap, FieldLabel, ConfirmDialog, LengthField, SmallTextField, HSpace
- `Editor.kt`: Tool, Editor
- `EditorScreen.kt`: Sheet, EditorScreen, toolHint, Pill, TopBar, SideButtons, ToggleCircle, toolIcon, ToolBar, ChipRow, SubTypes, PropsPanel, SmallAction, RoomProps, ElecProps, TextDialog, MenuSheet, FloorsSheet, PlanSettingsSheet, HelpSheet, SummaryPage, ExportSheet
- `Export.kt`: ExportOpts, Export
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, SmallNote, GlassChip, Segmented, GlassField, SettingRow, PlanSwitch, GlassDialog, StatTile, EmptyState, ResultRow, RoundAddButton ...
- `HomeScreen.kt`: HomeScreen, PlanCard, NewPlanDialog
- `MainActivity.kt`: MainActivity, App
- `Model.kt`: newId, Units, Room, Wall, OpenKind, Opening, Item, ItemKind, Items, Elec, ElecKind, ElecKinds, Wire, Label, Dim, Floor, Plan, Seg, Bounds, Geo, Fmt, Day ...
- `Renderer.kt`: ViewT, SelType, Sel, Palette, RenderOpts, Renderer
- `SettingsScreen.kt`: SettingsScreen
- `Store.kt`: Repo, Prefs
- `Theme.kt`: isDark, PlanTheme
- `Updater.kt`: 

### bd/shad/moving
- `BoxScreens.kt`: statusColor, BoxBadge, BoxRow, BoxesScreen, Count, BoxScreen, EditBoxScreen, PhotoScreen
- `Checklist.kt`: Checklist
- `Export.kt`: Export
- `Fmt.kt`: Fmt
- `Glass.kt`: MeshBackground, Glass, GlassCard, GlassCircleButton, PrimaryButton, GhostButton, LargeTitle, PageHeader, SectionLabel, SoftDivider, Bubble, Avatar, SmallNote, GlassChip, Segmented, GlassField, SettingRow, LemonSwitch, GlassDialog
- `HomeScreen.kt`: HomeScreen, StatLine, QuickTile
- `MainActivity.kt`: MainActivity, Tab, Page, Nav, App, TabBar, TabBarSpace
- `Model.kt`: newId, Clock, Phase, BoxStatus, optLongOrNull, JSONArray, Move, Task, Box, Expense, Contact, Progress, Plan
- `MoneyScreens.kt`: kindIcon, MoneyScreen, EditExpenseScreen
- `MoreScreens.kt`: MoreScreen, ContactsScreen, EditContactScreen, SearchScreen
- `MoveScreens.kt`: EditMoveScreen, MovesScreen, HomesScreen
- `Photos.kt`: Photos, PhotoThumb
- `Reminders.kt`: Reminders, ReminderReceiver, BootReceiver
- `Store.kt`: Repo, Prefs
- `TaskScreens.kt`: NoMoveYet, TaskRow, TasksScreen, atHour, EditTaskScreen
- `Theme.kt`: isDark, MovingTheme
- `Ui.kt`: ConfirmDialog, ProgressRing, Bar, EmptyState, TickCircle, ChipRow, Tag, PickField, DayPicker, ListPickDialog, verticalScrollSafe
- `Updater.kt`: 

### bd/shad/movein
- `MoveIn.kt`: Old, MoveIn, MoveActivity
