# Gallery (app 28): where things are
Open only the file named here; every file starts its parts with a one line `/** what it is */`. Find a part with `grep -n "class NAME\|object NAME\|fun NAME"`.
Code: `app/src/main/java/com/shad/photosearch/` (one package). Shared small helpers: `com/shad/syed/core/` (Ui, Api = settings, Store = data files, Host = window). Parts that were apps: module `voice/`; what it wears: module `skin/`.

| What | File: name |
|---|---|
| Window, three tabs, albums, boxes of Albums and Tools | Pages.kt: MainActivity, PhotosTab, Boxes, boxGrid |
| Where the app opens: at the top of Photos; the old place only within 30 minutes (`stays`, `keep`, SHORT) or with `stay_closed` | Pages.kt: MainActivity.stays, onStart, PhotosTab.back; Grid.kt home(), place(); Lock.kt App.long; test OpenTest.kt |
| Picture grid, choosing | Grid.kt, Thumbs.kt; order and groups: Order.kt, Groups.kt |
| Full screen picture, picker for other apps | Viewer.kt: ViewerActivity, PickActivity |
| What can be done with chosen pictures, sheets | Act.kt: Act, Sheet, askDelete |
| Reading photos of the phone | Lib.kt |
| Private, PIN | Lock.kt: Lock, LockActivity; hidden files: Safe.kt; backup: Backup.kt |
| **Top of the Photos page**, five designs (`photos_top`), the filters, small previews | Tops.kt: Tops.block, acts, TopMini; used by Pages.kt PhotosTab; colour of the title row: Host.kt headPaint |
| Settings, app icons, themes | Settings.kt: SettingsPage, OptPage; Looks.kt |
| Styles: list, who starts with which | Looks.kt: Looks (tidy = the change to Soft once, `look_v`); **Soft styles**: surfaces, shadows, slider, font `core/Soft.kt`; glass under the finger `core/Lens.kt` (one shader); colours in the Look lines of Looks.kt; pictures of both in every gallery-dev build: test SoftTest.kt, branch shots-gallery-dev |
| **Boxes** (64 dp box, line icon in its colour, name under it, three in a row) | Boxy.kt: Boxy.box, ink (colour of each icon), BoxGrid; used by boxGrid, Order.kt tile/choice, Act.kt Sheet.row, SettingsPage, Private, Clean up, Files, ToolActivity.bigButton. The only style since 2.1 |
| Look of Gallery in Text to voice | module `skin/` Skin.kt (Modifier.raised, sunk, press), filled by Lock.kt: skinOf; icons voice/ Ic.kt (the build takes only the signs named there, voice/build.gradle.kts: signs) |
| Photo editor | Editor.kt, Colour.kt, Heal.kt, Cutout.kt; the save question: Save.kt |
| Video studio | Studio.kt, Film.kt; Live Photo: Live.kt; collage: Collage.kt |
| Film player | Video.kt, Subs.kt (subtitles), Links.kt (online links); sound and equalizer: Ear.kt |
| Music | Music.kt, SongPage.kt |
| Camera | CameraPage.kt: CameraActivity (bind, zoomed), Lens.kt (looks), Shots.kt, Sizes.kt, Cam.kt |
| Battery: page clocks rest with the app (Lock.kt: PageClock), reading only a little on battery (Indexer.java) | |
| Quiet recorder, screenshots | Capture.kt: CaptureService, CapturePage; **0.5x / 0.6x wide: object Wide**; touch area, floating button: Touch.kt (what a finger did: class Taps; the short vibration: object Buzz; tools beside the small picture: object Side); long screenshot: Stitch.kt |
| PDF and text files | Files.kt, Pdf.kt, Build.kt; printer: Print.kt; scanner: Scan.kt |
| Notes and lists | Notes.kt |
| Send and receive near | Near.kt, NearPhone.kt (send; to the Mac: `Round.haul`, pieces on several lines, waits for a lost network; keep or delete: `Near.askDelete`); Take.kt, TakePhone.kt (receive); the MacBook with 6 numbers: Mac.kt (MacTalk, Mac, MacService, MacPage); cleared histories, arrival times: Past.kt; Google Drive: Drive.kt |
| People (videos: few moments each, only on the charger with a dark screen: Indexer.java still, People.film), clean up, clean voice, wallpaper, electricity | People.kt, Clean.kt, Hush.kt, Walls.kt, Power.kt |
| **New in 2.3**: window for one picture tool, A4 paper in millimetres, shared parts (pair, switchCard, pill, keepNew, keepEdited) | PageActivity.kt: PageActivity (words: card, passport, straight, times, dates, erase), A4, PaperView |
| ID page (finds the card, corners by hand) | Card.kt; the finding: Measure.kt Edges |
| Passport size | Passport.kt: PassportMath (sizes, places), PassportPage, FitPage |
| Straighten; Before and after | Straight.kt: StraightPage, TimesPage, SlideView; how far it leans: Measure.kt Tilt |
| Fix date (first five alone, checked, old dates in files/dates.json, Undo) | Dates.kt; the day in a file name: Measure.kt DateName |
| Erase (helper of 93 MB, loaded once to files/m/erase) | Erase.kt: Filler (download, model), ErasePage, RubView |
| Space map; On this day | Space.kt: SpacePage, OnThisDay, DayPage |
| Pen drive (Android's own file page permission, every copy read back) | Usb.kt |
| Guest mode; lock of one album | Guest.kt: Guest (guest_on), GuestActivity, AlbumLock; the way back to it: Lock.kt onActivityResumed; album without finger: Opt.byFinger |
| Speak to search | Speak.kt |
| Groups of Tools (order in `boxes_tools2`), boxes in the dots of a picture | Pages.kt: Boxes.TOOLS, toolGroups; Act.kt: Sheet.part; Viewer.kt: more |
| Update from inside | Fresh.kt |
| Text to voice | voice/: Screens.kt, Engines.kt (ElevenLabs, MODELS), PhoneVoice.kt (free voice of the phone), Store.kt |
| Data of old apps | Lock.kt: OLD_APPS, bd/shad/movein/MoveIn.kt |

Data: settings in prefs "mp" (Api.sp); the part Text to voice keeps its own in files `m/voice` and prefs `voice_*` (Part.kt). The Telegram cloud was taken out in 2.1; what it had left on a phone (`m/cloud`, `cloud_*`) is not touched.

Build and release: push to `gallery-dev` builds only; push to `photosearch` releases to both stores. Before a release: notes text (ONE line) in `.github/workflows/photosearch.yml`; `VERSION` is the name of this release, raise it by one step after it (1.9, then 2.0). Errors of a failed build: branch `shots-gallery-dev`. Test phone: branch `gallery-emu`.

Traps: pages scroll in `Roll` (core/Core.kt), never in a plain ScrollView: that one is stuck when a page ends inside its bottom padding (RollTest.kt). `res/xml/net.xml` lets only named sites through, a new site needs a line there. A method named wait() clashes with Java. `fun x() = a; next` on one line does not parse. Kotlin 1.9 here, Compose only in the two modules. Tests in app/src/test run in every build.
