# BD Map & Steps: code map

Rules, branches and how to release: `/AGENTS.md`.

Read this first, then open only the file and function you need. Paths are under `syed-map/app/src/main/java/` unless they start with `/`.
Package `bd.shad.map`, branch `map` (release) and `map-dev` (build only). Offline map and places data: `/syed-map/data/`.

## Map (process of the app, Jetpack Compose), `bd/shad/map/`
| What | Where |
|---|---|
| Window of the map, which tab shows, permissions, `geo:` links (`GeoActivity`) | `MapActivity.kt` |
| The five tabs at the bottom (Steps, Map, Bus train, Tools, More), one view for Steps and for the map's pages | `tools/MainBar.kt` |
| Which tab, place, search or trip is open (state) | `Ui.kt`: `object Ui`, `enum Tab` |
| Map screen: search bar, voice search (`Mic`), place card, directions, update card | `MapPage.kt` |
| Map look (layers button): colours of the map, river names, bridges, pins; sheets over the map (`Low`) | `MapLook.kt`; files `assets/theme/*.xml` from `/syed-map/data/make_vtm_theme.py` |
| Exact spot, pins in five colours, Nearest help, many stops | `SpotPages.kt`: `SpotPanel`, `PINS`, `HelpPanel`, `StopsPanel`; state in `Ui.kt` (`sheet`, `showHelp`, `bestOrder`) |
| Bridges, ferries, tolls on a way, order and km of stops | `Bridges.kt`, list `assets/bridges.json` from `/syed-map/data/bridges.py` |
| Fare check | `FarePage.kt`: rates in `Fares` |
| Search page, saved places (opened from More), save dialog, More tab (settings, app update) | `Pages.kt`: `SearchPage`, `SavedPage`, `SaveDialog`, `MorePage` (the update card is first) |
| The small "© OpenStreetMap" on the map and the licence notes behind it (must stay) | `Pages.kt`: `MapCredit`, placed in `MapPage.kt`: `Explore` |
| Bus, train, metro, services, helplines | `RidesPage.kt`, `Rides.kt`, `transit/Transit.kt`, lists in `assets/transit.json` made by `/syed-map/data/transit/` |
| Map drawing, camera, my position dot | `Engine.kt`, `Camera.kt`, `Locator.kt` (`onMap` = inside Bangladesh) |
| Route finding | `route/Router.kt`, `RoadGraph.kt`, `Steps.kt` (turns of a route, not walking steps) |
| Voice and tracking on a trip; ends by itself after arriving or 2 hours in one place | `Guide.kt`: `rest` |
| Search in places | `find/PlacesDb.kt`, `TextKey.kt`, `Kinds.kt` |
| Map download, whole or by division | `Pack.kt` (`work` whole, `some` divisions, `whole` = all parts are there), `PackService.kt`, page `OfflinePage.kt`, where the files lie `MapFiles.kt`, drawing of single divisions `Engine.kt`: `PartSource`; the pieces are made by `/syed-map/data/divide.py` (`bd-map-divide` workflow, `data/DIVIDE`) |
| Saved places and settings (file `settings`, `saved.json`) | `Store.kt` |
| Update from inside the app (reads `app.json` in release `map-data-2`) | `Updater.kt`, `/syed-map/data/appjson.py` |
| Colours, cards, buttons, switches; the soft surfaces of Compose (`raised`, `floating`, `sheet`, `hollow`, `picked`, `glassy`) | `Look.kt`; which look: `com/shad/syed/core/Look.kt`: `Style` (Soft, Soft glass, Neon; dark, light, phone), kept in `files/look.json` for both processes |

## Tools (own process `:tools`, Android views)
| What | Where |
|---|---|
| The Tools tab: 12 icons in three groups | `bd/shad/map/ToolsPage.kt`, list `tools/TripPages.kt`: `ToolActivity.LIST` |
| Trip replay, fastest trips, trip costs | `tools/TripPages.kt` |
| Usual time, jam memory, travel hours, travel year | `tools/TimePages.kt` |
| 64 districts, distances | `tools/LandPages.kt`, `Land.kt` (`District`, `Visits`, `Distances`, `Spots`) |
| Rain and storm (Open-Meteo, GDACS) | `tools/RainPage.kt` |
| Arrival alarm (opened from Bus and train) | `tools/Alarm.kt`: `Arrival`, `AlarmService`, `AlarmPage` |
| Sums of the trips (no Android in it), the way of a trip, the list of trips | `tools/TripMath.kt`, `Paths.kt`, `Trips.kt` |
| Small map in the tools, shared pieces of the pages | `tools/MiniMap.kt`, `tools/Parts.kt` |
| Icons, drawn from numbers | `com/shad/syed/core/Ico.kt` |
| Start of the process, hourly work, theme of a page, way back to the map | `bd/shad/map/tools/Tools.kt`: `Tools.init`, `ToolHost` |
| Data from the old SYED Steps and SYED Speedometer | `tools/Tools.kt`: `Move` |
| **Steps** (all in `bd/shad/steps/`) | |
| the page, and how the boxes stand in two columns | `StepsPage.kt` |
| which boxes, their order, half or full, small or normal, on or off (key `st_board`) | `Board.kt`, page `ArrangePage.kt` |
| box Today, with its arrows and the choice day to all time | `BoxToday.kt` |
| box Chart (short bars, days to all) | `BoxChart.kt` |
| boxes This week, This year, All time | `BoxTotals.kt` |
| boxes Your best; Marks; By day and By month; Share | `BoxBest.kt`; `BoxMarks.kt`; `BoxLists.kt`; `BoxShare.kt` |
| all sums of days, weeks, months, years, their names and comparisons | `StepsData.kt`: `Data`, `Span`; test `BoardTest.kt` |
| Share or save: the page, and the drawing of the report | `SharePage.kt`, `Report.kt` |
| the list in Settings; the update card on top of it | `SettingsList.kt`, `UpdateCard.kt` |
| height, weight, birth year, step length; km and energy from them | `BodyPage.kt`: `Body`, `BodyPage`; the turning wheels `Wheel.kt` |
| other pages of Settings | `MeasurePage.kt`, `CheckPage.kt`, `RemindPage.kt`, `BackupPage.kt`, `Themes.kt` |
| bars; small shared pieces (date changer `turner`, `menu`, `fit`, `count`, `Toggle`, `Fmt`, `Week`); drawing | `Bars.kt`; `Parts.kt`; `Draw.kt` |
| the counting (no Android in it, tested by `EngineTest.kt`) | `Engine.kt` |
| sensor, all-day service, notification (`CountService.words`, one line; `CountNote` brings it back after a swipe) | `Count.kt`: `Count`, `CountService`, `Notes`, `Clock` |
| boxes for the home screen | `Widgets.kt` |
| Is a newer app out (`files/news.json`, for both processes); the colour that moves in the settings button | `bd/shad/map/Newer.kt`; `com/shad/syed/core/Host.kt`: `IconBtn.news` |
| Soft theme: shadows, recessed surfaces, slider (also used by the map's `Look.kt`); the glass under the finger | `com/shad/syed/core/Soft.kt`, `Lens.kt` |
| Pictures of the pages in the themes, made by every build on `map-dev` (`soft-pictures.tar.gz` in release `map-work`) | `/syed-map/app/src/test/.../SoftTest.kt`; sums `TripTest.kt` |
| Speed meter: GPS sums, service (a forgotten trip ends by itself: `still`), page, saved trips | `bd/shad/speedmeter/SpeedMeter.kt`: `Trip`, `TripService`, `SpeedMeterScreen` |
| Weather: fetch, alerts, page | `bd/shad/weather/Weather.kt`: `Weather`, `WeatherScreen` |
| Weather places, the round gauge, icons | `com/shad/syed/core/Shared.kt`: `Places`, `Loc`, `GaugeView`, `IconView` |
| Window with header, back and settings | `com/shad/syed/core/Host.kt` |
| Files, settings, colours, buttons, notifications | `com/shad/syed/core/Core.kt`: `Store`, `Api`, `Ui`, `toolNotify` |

Data of the tools: `files/steps.json`, `hours-YYYY-MM.json`, `walks.json`, `walk_now.json`, `steps_log.json`, `trips.json`, `paths/<id>.txt` (way of a trip), `land.json` (districts), `weather.json`; settings file `mp` (keys `st_*` steps, `trip_*` speed, `w_*` and `loc_weather` weather, `moved_*` old apps).

## Build and release
1. New version name: `versionName` in `/syed-map/app/build.gradle.kts` (1.1, 1.2 ... 1.9, 2.0). The inner number is the run number of the workflow and goes up by itself.
2. Text for people: `/syed-map/NOTES.md`.
3. Push to `map-dev` = build and unit tests only. Push to `map` = the same, then release `map-build-N` and `app.json`. Both stores read that release.
4. `/syed-map/test/go.txt` changed on `map-dev` = run on a test phone (`map-try.yml`).
5. `/syed-map/test/steps.txt` changed on `map-dev` = short run of the update, steps and menu (`map-steps-try.yml`, `test/steps.py`, pretend sensor `test/Fake.kt`); pictures in `steps-try-N.tar.gz` in release `map-work`.

## Traps
- The look has a file of its own (`look.json`). The first start of 1.4 takes the choice of 1.3 over (`Style.old`).
- The map writes only `seen-map.txt` and `guided/` for the tools; they take them in (`Visits.all`, `Trips.guided`).
- The files of single divisions have the full length with zeros in between; pieces are laid over them with OR. Zero roads in the graph mean "not allowed".
- Whoever has the whole map must never have to download it again: dividing uses the map that is out now, its version stays.
- `Soft.kt` draws on the main thread only (shared paints). The first software drawing of a page cuts the shadows, the second doesn't; on a phone it is right at once.
- No daily goal any more (his word, Dec 26 2026): bars have no line through them, the highest bar is the strong one. The old setting `st_goals` stays unread in `mp`.
- Walks are not shown since 1.5 (his word), but still found and kept in `walks.json`.
- Battery is a rule of his: nothing in the background without need. In the background run only the step sensor (collected by the phone, no wake lock) and an hourly job; weather alerts every 3 hours and only after the weather was opened once.
- No list of credits in the pages (his word); what the licences ask for is behind the small text on the map.
- Only the `:tools` process may open the settings file `mp` or the files of the tools: two processes writing one settings file lose data. The map must not read steps directly.
- `MapApp.onCreate` runs in both processes; the map parts are not started in `:tools`.
- `bd.shad.map.Store` and `com.shad.syed.core.Store` are two different things, `route/Steps.kt` is about turns.
- Notification numbers in use: 1 steps, 11 to 13 steps alerts, 31 and 32 trip, 33 and 34 arrival alarm, 41 map download, 42 directions, 70 to 90 weather. Job 9200.
- The signing key of this app is not the key of SYED Steps or SyedPlus. Those can't share data with it directly; the last versions of Steps (2.2) and Speedometer (1.1) hand it out after checking this app's key fingerprint.
- The repository is public: no home places, names or keys in the code.
- Changed `data/VERSION` makes a new map download for everybody.
