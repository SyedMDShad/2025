# Live Sports & TV (app 14, joined with SYED Sports, app 15): code map

Branch `live`, folder `syed-live/`, package `bd.shad.live`. Open only the file named here.
All paths below start at `app/src/main/java/bd/shad/`.

## Pages and features
| What | File, function |
|---|---|
| Bottom bar, which tab is which number, opening a tab from a notification | live/MainActivity.kt: `Tabs`, `TabBar`, `TAB_SPORTS`, `readIntent` |
| Mini player above the bar, small floating window, full screen | live/MainActivity.kt: `MiniPlayer`, `enterPip`, `setFullscreen` |
| TV tab, search, countries | live/TvScreens.kt: `TvTab`, `CountryPickerScreen` |
| TV player page | live/PlayerScreen.kt; playing itself: live/PlayerHub.kt, live/PlaybackService.kt |
| Radio | live/Radio.kt (list), live/RadioScreens.kt (pages) |
| Favourites tab, Settings tab, backup, About text | live/OtherScreens.kt: `FavouritesTab`, `SettingsTab` |
| Sports tab: chips on top, which page shows | sports/SportsTab.kt: `SportsTab` |
| Free sports channels page | live/FreeSports.kt: `FreeSportsPage` |
| My matches, cricket and football scores | sports/HomeScreens.kt: `HomeScreen`, `ScoresScreen` |
| One match, tables | sports/MatchScreens.kt; my teams, team page, add team: sports/TeamScreens.kt |
| Sports alerts page (in Settings) | sports/SettingsScreen.kt: `SportsAlertsScreen` |
| Goal, wicket and start alerts, live score bar, alarms | sports/Live.kt: `Alerts`, `LiveService`, `Planner`, `Notifier` |
| Reading ESPN | sports/Espn.kt, joined lists: sports/Feed.kt, network and cache: sports/Net.kt |
| Teams coming over from the old SYED Sports | sports/Handover.kt (the other half is in branch `sports`, sports/HandoverProvider.kt) |
| Button that gets the last version of the old app | sports/OldApp.kt |
| In-app update | live/Updater.kt |
| Colours | live/Theme.kt (sports pages take them through sports/Theme.kt) |
| Buttons, cards, rows | live/Glass.kt, live/Widgets.kt; the sports pages have their own in sports/Glass.kt, sports/Ui.kt |

## Channel lists
`tools/make_data.py`, run by `.github/workflows/syed-live-data.yml` (starts on a push that changes tools/, or by hand), writes channels.json and radio.json to branch `live-data`. Phones read it from there once a day, so adding a channel needs no app update.
Free sports channels: `FREE_SPORTS` in that file (channel id and the broadcaster's own hosts). Pay channels and betting stay out.

## Data on the phone
- live/Store.kt: file `live-data.json` (favourites, settings). sports/Store.kt: preferences `sports` (teams, alerts).

## Build and release
Push to `live` builds, checks that it starts, and releases as tag `live-build-<run number>` in both stores. For a new version change: `versionName` in app/build.gradle.kts, the release `name:` in .github/workflows/syed-live.yml, and release-notes.md. Put `[no release]` in the commit message to build only.

## Traps
- The code number is the workflow run number; never start a new workflow file for it, the number would fall back.
- Two `Store`, `Net`, `Notifier` objects exist, one per package: inside bd.shad.sports the short name means the sports one.
- WorkManager's `PlanWorker` is kept in app/proguard-rules.pro.
- The build takes the lists from branch live-data, so after changing tools/ let that workflow finish first.
