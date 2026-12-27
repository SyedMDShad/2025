# Gallery (app 28): where things are
Open only the file named here; every file starts its parts with a one line `/** what it is */`. Find a part with `grep -n "class NAME\|object NAME\|fun NAME"`.
Code: `app/src/main/java/com/shad/photosearch/` (one package). Shared small helpers: `com/shad/syed/core/` (Ui, Api = settings, Store = data files, Host = window). Parts that were apps: module `voice/`; what it wears: module `skin/`.

| What | File: name |
|---|---|
| Window, three tabs, albums, boxes of Albums and Tools | Pages.kt: MainActivity, PhotosTab, Boxes, boxGrid |
| Where the app opens: at the top of Photos; the old place only within 30 minutes (`stays`, `keep`, SHORT) or with `stay_closed` | Pages.kt: MainActivity.stays, onStart, PhotosTab.back; Grid.kt home(), place(); Lock.kt App.long; test OpenTest.kt |
| Picture grid, choosing | Grid.kt (hold while choosing = peek), Thumbs.kt (small pictures; **which way is up: object Upright**, answers in files/turns.bin); order and groups: Order.kt, Groups.kt |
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
| Video studio | Studio.kt: StudioPage (first page: Start new, Drafts, Finished videos), StudioActivity, object Studio (`studio_done`); Film.kt (drafts: files/studio/<id>.json); Live Photo: Live.kt; collage: Collage.kt |
| Film player | Video.kt, Subs.kt (subtitles), Links.kt (online links); sound and equalizer: Ear.kt |
| Music | Music.kt, SongPage.kt |
| Camera | CameraPage.kt: CameraActivity (bind, zoomed), Lens.kt (one shader for live and photo: LensPaint; Look3), Shots.kt, Sizes.kt, Cam.kt |
| **Camera: Filters, Beauty, Makeup, Stickers** | Booth.kt: Booth (buttons, sheet, "all" sheet, slider), Sign (icons), Deco; FaceMap.kt: Style (TOOLS, what is chosen, pref `cam_style`), Make (colours), Head (lines of a face, pushes = shape), Makeup.sheet, Sticker |
| Camera pack (one file: photosearch/pack/camera-pack-1.zip, fetched by its commit; a new pack = new file, SIZE, SUM, FROM; kept in files/m/camera) | Pack.kt: Pack (SIZE, SUM, FROM), PackPage. What comes with the app: assets/camera (looks, makeup, stickers, more.json = names still to get, t/ = small pictures). All made by gallery-2.4/demo/src/pack.py in the project files |
| Battery: page clocks rest with the app (Lock.kt: PageClock), reading only a little on battery (Indexer.java) | |
| Quiet recorder, screenshots | Capture.kt: CaptureService, CapturePage; **0.5x / 0.6x wide: object Wide**; touch area, floating button: Touch.kt (what a finger did: class Taps; the short vibration: object Buzz; tools beside the small picture: object Side); long screenshot: Stitch.kt |
| PDF and text files | Files.kt, Pdf.kt, Build.kt; printer: Print.kt; scanner: Scan.kt |
| Notes and lists | Notes.kt |
| Send and receive near | Near.kt, NearPhone.kt (send; to the Mac: `Round.haul`, pieces on several lines, waits for a lost network; keep or delete: `Near.askDelete`); Take.kt, TakePhone.kt (receive); the MacBook with 6 numbers: Mac.kt (MacTalk, Mac, MacService, MacPage); cleared histories, arrival times: Past.kt; Google Drive: Drive.kt |
| People (videos: few moments each, only on the charger with a dark screen: Indexer.java still, People.film), clean up, clean voice, wallpaper, electricity | People.kt, Clean.kt, Hush.kt, Walls.kt, Power.kt |
| **New in 2.3**: window for one picture tool, A4 paper in millimetres, shared parts (pair, switchCard, pill, keepNew, keepEdited) | PageActivity.kt: PageActivity (words: card, pack, straight, times, dates, erase), A4, PaperView |
| ID page (finds the card, corners by hand) | Card.kt; the finding: Measure.kt Edges |
| Straighten; Before and after | Straight.kt: StraightPage, TimesPage, SlideView; how far it leans: Measure.kt Tilt |
| Fix date, only for one picture, from its dots (checked, old date in files/dates.json, Undo) | Dates.kt; the day in a file name: Measure.kt DateName |
| Erase (helper of 93 MB, loaded once to files/m/erase) | Erase.kt: Filler (download, model; `around` = 3.6 times what goes, less turns the place dark and blue), ErasePage, RubView |
| Space map; On this day | Space.kt: SpacePage, OnThisDay, DayPage |
| Pen drive (Android's own file page permission, every copy read back) | Usb.kt |
| Lock of one album | AlbumLock.kt; album without finger: Opt.byFinger |
| Speak to search | Speak.kt |
| Groups of Tools (order in `boxes_tools2`), boxes in the dots of a picture | Pages.kt: Boxes.TOOLS, toolGroups; Act.kt: Sheet.part; Viewer.kt: more |
| Update from inside | Fresh.kt |
| Text to voice | voice/: Screens.kt, Engines.kt (ElevenLabs, MODELS), PhoneVoice.kt (free voice of the phone), Store.kt |
| Data of old apps | Lock.kt: OLD_APPS, bd/shad/movein/MoveIn.kt |

Data: settings in prefs "mp" (Api.sp); the part Text to voice keeps its own in files `m/voice` and prefs `voice_*` (Part.kt). The Telegram cloud was taken out in 2.1; what it had left on a phone (`m/cloud`, `cloud_*`) is not touched.

Build and release: push to `gallery-dev` builds only; push to `photosearch` releases to both stores. Before a release: notes text (ONE line) in `.github/workflows/photosearch.yml`; `VERSION` is the name of this release, raise it by one step after it (1.9, then 2.0). Errors of a failed build: branch `shots-gallery-dev`. Test phone: branch `gallery-emu`.

Traps: pages scroll in `Roll` (core/Core.kt), never in a plain ScrollView: that one is stuck when a page ends inside its bottom padding (RollTest.kt). `res/xml/net.xml` lets only named sites through, a new site needs a line there. A method named wait() clashes with Java. `fun x() = a; next` on one line does not parse. Kotlin 1.9 here, Compose only in the two modules. Tests in app/src/test run in every build.
