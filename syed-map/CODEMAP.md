# BD Map & Speed Meter: code map

Read this first, then open only the file and function you need. Paths are under `syed-map/app/src/main/java/` unless they start with `/`.
Package `bd.shad.map`, branch `map` (release) and `map-dev` (build only). Offline map and places data: `/syed-map/data/`.

## Map (process of the app, Jetpack Compose), `bd/shad/map/`
| What | Where |
|---|---|
| Bottom bar, which tab shows, permissions, `geo:` links | `MainActivity.kt`: `Tabs`, `Root`, `shared` |
| Which tab, place, search or trip is open (state) | `Ui.kt`: `object Ui`, `enum Tab` |
| Map screen: search bar, place card, directions, update card | `MapPage.kt` |
| Search page, Saved tab, save dialog, More tab (settings, app update, credits) | `Pages.kt`: `SearchPage`, `SavedPage`, `SaveDialog`, `MorePage` |
| Bus, train, metro, services, helplines | `RidesPage.kt`, `Rides.kt`, `transit/Transit.kt`, lists in `assets/transit.json` made by `/syed-map/data/transit/` |
| Map drawing, camera, my position dot | `Engine.kt`, `Camera.kt`, `Locator.kt` (`onMap` = inside Bangladesh) |
| Route finding | `route/Router.kt`, `RoadGraph.kt`, `Steps.kt` (turns of a route, not walking steps) |
| Voice and tracking on a trip | `Guide.kt` |
| Search in places | `find/PlacesDb.kt`, `TextKey.kt`, `Kinds.kt` |
| Map download | `Pack.kt`, `PackService.kt` |
| Saved places and settings (file `settings`, `saved.json`) | `Store.kt` |
| Update from inside the app (reads `app.json` in release `map-data-2`) | `Updater.kt`, `/syed-map/data/appjson.py` |
| Colours, cards, buttons | `Look.kt` |

## Tools (own process `:tools`, Android views)
| What | Where |
|---|---|
| The Tools tab with its three cards | `bd/shad/map/ToolsPage.kt` |
| Start of the process, 15 minute work, theme of a page, way back to the map | `bd/shad/map/tools/Tools.kt`: `Tools.init`, `ToolHost` |
| Data from the old SYED Steps and SYED Speedometer | `tools/Tools.kt`: `Move` |
| Steps: pages Today, History, Walks, Records | `bd/shad/steps/Pages.kt`: `DayPage`, `HistoryPage`, `WalksPage`, `RecordsPage`; `Root` = its bar |
| Steps: settings, goal, step length, counting check, reminders, backup, share picture | `bd/shad/steps/More.kt` |
| Steps: the counting (no Android in it, tested by `/syed-map/app/src/test/.../EngineTest.kt`) | `bd/shad/steps/Engine.kt` |
| Steps: sensor, all-day service, notification, goal, distance | `bd/shad/steps/Count.kt`: `Count`, `CountService`, `Notes`, `Clock`, `Body` |
| The 8 themes (also for speed meter and weather) | `bd/shad/steps/Themes.kt` |
| Bars, calendar, icons of steps | `bd/shad/steps/Views.kt` |
| Boxes for the home screen | `bd/shad/steps/Widgets.kt` |
| Speed meter: GPS sums, service, page, saved trips | `bd/shad/speedmeter/SpeedMeter.kt`: `Trip`, `TripService`, `SpeedMeterScreen` |
| Weather: fetch, alerts, page | `bd/shad/weather/Weather.kt`: `Weather`, `WeatherScreen` |
| Weather places, the round gauge, icons | `com/shad/syed/core/Shared.kt`: `Places`, `Loc`, `GaugeView`, `IconView` |
| Window with header, back and settings | `com/shad/syed/core/Host.kt` |
| Files, settings, colours, buttons, notifications | `com/shad/syed/core/Core.kt`: `Store`, `Api`, `Ui`, `toolNotify` |

Data of the tools: `files/steps.json`, `hours-YYYY-MM.json`, `walks.json`, `walk_now.json`, `steps_log.json`, `trips.json`, `weather.json`; settings file `mp` (keys `st_*` steps, `trip_*` speed, `w_*` and `loc_weather` weather, `moved_*` old apps).

## Build and release
1. New version name: `versionName` in `/syed-map/app/build.gradle.kts` (1.1, 1.2 ... 1.9, 2.0). The inner number is the run number of the workflow and goes up by itself.
2. Text for people: `/syed-map/NOTES.md`.
3. Push to `map-dev` = build and unit tests only. Push to `map` = the same, then release `map-build-N` and `app.json`. Both stores read that release.
4. `/syed-map/test/go.txt` changed on `map-dev` = run on a test phone (`map-try.yml`).

## Traps
- Only the `:tools` process may open the settings file `mp` or the files of the tools: two processes writing one settings file lose data. The map must not read steps directly.
- `MapApp.onCreate` runs in both processes; the map parts are not started in `:tools`.
- `bd.shad.map.Store` and `com.shad.syed.core.Store` are two different things, `route/Steps.kt` is about turns.
- Notification numbers in use: 1 steps, 11 to 13 steps alerts, 31 trip, 41 map download, 42 directions, 70 to 90 weather. Job 9200.
- The signing key of this app is not the key of SYED Steps or SyedPlus. Those can't share data with it directly; the last versions of Steps (2.2) and Speedometer (1.1) hand it out after checking this app's key fingerprint.
- The repository is public: no home places, names or keys in the code.
- Changed `data/VERSION` makes a new map download for everybody.
