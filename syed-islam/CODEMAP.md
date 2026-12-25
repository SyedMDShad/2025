# Islam (app 9, joined with SYED Silent, app 34, and the namaz lessons, app 57): code map

Branch `islam`, folder `syed-islam/`, package `bd.shad.islam`. Open only the file named here.
Paths start at `app/src/main/java/bd/shad/islam/`. Texts are in `app/src/main/assets/`.

## Pages and features
| What | File, function |
|---|---|
| Which page is open, the six tabs | MainActivity.kt: `Route`, `Root` |
| Today tab | TodayScreen.kt; place by itself: Location.kt |
| Prayer times maths, `fmtTime` | Prayer.kt; month page: ToolsScreens.kt |
| Silent at prayer times, own time for a prayer, own quiet times | Extras.kt: `AutoSilent` (times and sound), `SilentScreen`, `AutoSilentCard` |
| Times coming over from the old SYED Silent | SilentHandover.kt (other half: private repo syedplus, satellites/core HandOver.kt and satellites/silent App.kt) |
| Button that gets the last version of the old app | OldApp.kt |
| Whole Quran download, spoken meaning | Extras.kt |
| Prayer alerts, tracker, tasbih, qibla, calendar | Features.kt; widget: Widget.kt |
| Quran | Quran.kt (texts, player), QuranScreens.kt (pages) |
| Hadith | Hadith.kt, HadithChapters.kt, HadithScreens.kt |
| Offline library download, tafsir, explained hadith | Library.kt, LibraryScreens.kt |
| Learn tab, duas, 99 names, guides, timelines, words | LearnScreens.kt: `LearnHome`, `DuaList`, `GuideScreen` ... |
| Namaz and khutba lessons | LearnScreens.kt: `LessonCategories`, then `DuaList(cat, "lessons")`; text: assets/learn/lessons.json |
| Ramadan | RamadanScreens.kt |
| Ask (fatwa) | AskScreens.kt, Fatwa*.kt |
| Settings, themes | SettingsScreen.kt, Theme.kt; saved in Store.kt |
| Bangla for every English line | Strings.kt (English is the key; a new line needs its Bangla there) |
| In-app update | Updater.kt |

## Where the texts come from
- learn/*.json except lessons and ramadan: `prep/learn/build.py`. Ramadan: `prep/ramadan/make.py`. Library: `prep/library/build.py`.
- lessons.json: `prep/learn/lessons_check.py`. It takes from the old app only Arabic that stands word for word in a hadith book of the library (weak ones left out), and ayahs as references. Khutba texts written by Claude, masala answers, lives of sahaba, bayan and tajweed lessons were left out on purpose: no source could be checked. He wants only authentic content here.

## Build and release
Push to `islam` builds, runs the tests and the short check on the emulator (keep it), and releases as tag `islam-build-<run number>` in both stores. For a new version change: `versionName` in app/build.gradle.kts, the release `name:` in .github/workflows/syed-islam.yml, and release-notes.md. `[no release]` in the commit message builds only.

## Traps
- The code number is the workflow run number; never start a new workflow file for it.
- Silent: a phone that was already quiet is left alone, and the sound returns only if nobody changed it meanwhile.
- `windows()` joins times that touch; index 9 (`QUIET`) is an own quiet time, not a prayer.
- Hadith numbers are the ones of the library's edition; other print editions can differ.
