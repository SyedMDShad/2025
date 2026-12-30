# Gallery (app 28): where things are

One page, box or tool = one file. Find the row for what is asked, open only that file. All paths begin at `app/src/main/java/com/shad/photosearch/`. The folders are only for finding things: every file is in the one package `com.shad.photosearch`, so nothing has to be imported between them. Java files lie directly in that folder.

**A file over 15 KB: read only its part.** Lines are long, so cut them:
`grep -nE '── |/\*\* |fun NAME' FILE | cut -c1-150` shows the headlines, `sed -n 'A,Bp' FILE` the lines between two of them.

## Start, the three tabs, boxes
| What | File |
|---|---|
| Window with the bar Photos, Albums, Tools; opens at the top, the old place only within 30 minutes or with "Open where you left off" (`stays`, `keep`, `stay_closed`; test OpenTest) | start/MainActivity.kt |
| The app itself, which style is on, page clocks rest with the app, data of old apps | start/App.kt; `bd/shad/movein/MoveIn.kt` |
| **All boxes of Tools and Albums**: list, names, icons, groups (`Boxes.TOOLS`, `toolGroups`, order in `boxes_tools2`); choosing a picture for a tool (`Pick`) | start/ToolBoxes.kt |
| Tools page; what shows under All; moving the boxes | start/ToolsTab.kt; start/ArrangePage.kt |
| Update from inside the app | start/Fresh.kt |

## Photos and albums
| What | File |
|---|---|
| Photos page, its filters | photos/PhotosTab.kt |
| Top of the Photos page, five designs (`photos_top`) and their small previews | photos/Tops.kt (colour of the title row: `core/Host.kt` headPaint) |
| Every page with a grid: bar while choosing (Share, Favorite, Move, Delete, **More** = `GridPage.normal`), go to a date | photos/GridPage.kt |
| The grid itself: choosing by holding, peek, handle with the month | photos/Grid.kt |
| Small pictures; which way is up (`Upright`, files/turns.bin) | photos/Thumbs.kt |
| Reading the photos of the phone, options (`Opt`) | photos/Lib.kt, Media.java |
| Search page; speaking; reading words in pictures | photos/SearchPage.kt; photos/Speak.kt; Indexer.java, Reader.java, Db.java, ScanJob.java, ScanService.java |
| Order; Recent; On this day; Fix date (old dates in files/dates.json, Undo) | photos/Order.kt; photos/Recent.kt; photos/OnThisDay.kt; photos/Dates.kt |
| Albums page; one album; bin; groups (Documents, Medical ...); lock of one album | albums/AlbumsTab.kt; AlbumPage.kt; BinPage.kt; Groups.kt; AlbumLock.kt |
| People: page; what is known of faces; finding faces; their data | people/PeoplePage.kt; People.kt; FaceReader.kt; FaceDb.kt |

## Open picture, sending, other apps
| What | File |
|---|---|
| **Full screen picture**, the buttons below, its **More** sheet (`more`), details, set as, slideshow | viewer/ViewerActivity.kt |
| Live Photo; choosing a picture, video or sound for another app; Gallery as a place in the phone's Files page (`GalleryDocs`, read only). The phone's own photo picker takes no other app | viewer/Live.kt; viewer/PickActivity.kt; viewer/PickSound.kt; send/GalleryDocs.kt |
| **Files of other apps**: "Gallery" in their share list, the sheet View, Play, Edit, Save, Send (test ArriveTest). Which kinds open with Gallery: the `intent-filter` lines in AndroidManifest.xml | send/Arrive.kt |
| The phone's share list, **Secure Folder**, any number of files in parts | send/SendOut.kt |
| What is done with chosen pictures: share, hide, move, delete, rename, wallpaper | send/Act.kt |
| Choosing files and **whole folders** to send (`AllPage`; `Near.places` = which folder a file arrives in, `Give.at`, `Inbox.places`) | send/CameFiles.kt; Round.kt; Inbox.kt |
| Nearby phone or computer: choosing, page, service, the transfer, local networks | send/Near.kt; NearPage.kt; NearService.kt; Round.kt; Lan.kt |
| Receiving: page Send and receive; receiver; service; one coming file; list of all; cleared lists | send/SharePage.kt; Take.kt; TakeService.kt; Inbox.kt; CameFiles.kt; Past.kt |
| MacBook with 6 numbers: page; what is kept; talk; fetching files | send/MacPage.kt; Mac.kt; MacTalk.kt; MacService.kt |
| Google Drive: handing over; its page. Pen drive: reading and writing; its page | send/Drive.kt; DrivePage.kt; Usb.kt; UsbPage.kt |

## Private
| What | File |
|---|---|
| PIN rules; PIN page; hidden files, moving, bin; pages of Private; backup | private/Lock.kt; LockActivity.kt; Safe.kt; PrivatePage.kt; Backup.kt |

## Sensitive (Tools)
| What | File |
|---|---|
| Rules: groups, limits of Low, Medium, High, moments of a video (`SensRules`, test SensTest) | sensitive/SensRules.kt |
| **Groups** (`KINDS`: a new group is one line), what the owner chose, the lists, what stays out of Photos (`veil`, used in photos/Lib.kt), moving into Pictures/Sensitive, how warm the battery may get (`HEATS`) | sensitive/Sens.kt |
| The three models (assets/sensitive, licences beside them; c.onnx finds bare parts of the body, `parts`; a new or changed model = raise `SensRules.NOW`, then all files are looked at once more, older finds first); what is remembered (sensitive.db: numbers, not verdicts); the scan, its service and its job on the charger | sensitive/SensFinder.kt; SensDb.kt; SensRun.kt |
| Pages: first page, one group, one file, blur (`Fog`), what can be done (`SensAct`); settings | sensitive/SensPage.kt; SensOpt.kt |

## Photo tools
| What | File |
|---|---|
| Photo editor: page; the picture on it; dials, colour pad, curves | edit/PhotoEditor.kt; Stage.kt; EditViews.kt |
| **Stickers and shapes** of both editors, all drawn by our own lines (a new one is a name in `GROUPS` and a line in `draw`) | studio/Stamp.kt |
| Editor: settings of one edit and the filter list; the colour work (shader); the full size file; colour page; same sums in numbers | edit/Edit.kt; Paintbox.kt; Darkroom.kt; ColourPanel.kt; Grade.kt |
| Heal; what happens at saving (copy first); look of the dark editors | edit/Heal.kt; Save.kt; Dark.kt |
| Cut out; collage | edit/Cutout.kt; Collage.kt |
| Erase: page; the helper of 93 MB, loaded once (`around` = 3.6 times what goes, less makes a dark spot) | edit/ErasePage.kt; Filler.kt |
| Straighten; Before and after; ID page; their sums | edit/StraightPage.kt; TimesPage.kt; CardPage.kt; Measure.kt |
| Window of one picture tool, A4 paper, shared parts of these pages | edit/PageActivity.kt |
| Older tools: compress, audio editor | ToolActivity.java, Tools.java, MediaTools.java, Photos.java, EditorActivity.java |

## Video, studio, music, sound
| What | File |
|---|---|
| **Video player**: page, buttons, fingers, small window | video/VideoActivity.kt (57 KB: read by part); the line below: video/FilmBar.kt |
| Subtitles: files; from the internet. Online links; the page Video player. Making a player; where a film was left | video/Subs.kt; SubNet.kt; Links.kt; OnlinePage.kt; Players.kt; Watch.kt |
| Studio: first page and drafts; the editor; the strip and the words; a film in numbers; the saved file | studio/StudioPage.kt; StudioActivity.kt; Strip.kt; Film.kt; Maker.kt |
| Studio: drawing with a finger; **soundtracks** (made by pack/tunes/make.py, fetched by commit; a changed file needs its new size and SHA-256) | studio/Pad.kt; Tunes.kt |
| **Audio editor**: cutting by hand, sizes, quality, fades (the page itself is in MediaTools.java) | music/CutCard.kt |
| Music page; song page; words; the bars; service; songs and lists | music/MusicPage.kt; SongActivity.kt; Lyrics.kt; Wave.kt; MusicService.kt; Song.kt |
| Equalizer: sheet; sound work. Clean voice: page; work | music/EarPanel.kt; Ear.kt; HushPage.kt; Hush.kt |
| Text to voice | module `voice/`: Screens.kt, Engines.kt (ElevenLabs, MODELS), Gemini.kt (Google's voices: moods, speeds, limits, pieces of a long text), GeminiPage.kt, PhoneVoice.kt, Store.kt; its look: module `skin/`, filled by `skinOf` in start/App.kt; only signs named in voice/build.gradle.kts are built in |

## Camera, recorder
| What | File |
|---|---|
| Camera page, taking, zoom; frame and shutter | camera/CameraActivity.kt; CameraParts.kt |
| Filters, Beauty, Makeup, Stickers: buttons and sheets; cells and signs; what is chosen; lines of a face; painting | camera/Booth.kt; BoothParts.kt; Style.kt; FaceMap.kt; Makeup.kt |
| One shader for the live picture and the photo; megapixels; saving a photo; the phone's camera | camera/Lens.kt; Sizes.kt; Shots.kt; Cam.kt |
| Camera pack (`pack/camera-pack-1.zip`, fetched by its commit; a new pack = new file, SIZE, SUM, FROM; kept in files/m/camera; small part in assets/camera) | camera/Pack.kt; PackPage.kt |
| Recorder and screenshots: page; rules, places, 0.5x wide (`Wide`); recording; touch at the front camera, floating button, tools after a screenshot; parts of the touch; where the touch works; home screen buttons; long screenshot | capture/CapturePage.kt; Capture.kt; CaptureService.kt; CaptureTouch.kt; TouchParts.kt; SpotPage.kt; CaptureWidgets.kt; Stitch.kt |

## Files, notes, other tools
| What | File |
|---|---|
| Files and PDF: list; open file; PDF page; sign and turn pages; text page; making a PDF; PDF work; which files count | files/FilesPage.kt; FileActivity.kt; PdfPage.kt; SignPage.kt; TextPage.kt; BuildPage.kt; Pdf.kt; Docs.kt (also `busy`, the sheet while something works) |
| Printer; scan page and words of a picture; is it paper? | files/Print.kt; ScanPage.kt, Scanner.java; Paper.kt |
| Notes: list; one note; what is kept | notes/NotesPage.kt; NotePage.kt; Notes.kt |
| Clean up: page; same pictures and rubbish. Space map. Wallpaper | tools/CleanPage.kt; Clean.kt; SpacePage.kt; Walls.kt |
| Electricity: page; reading and picture; the owner's own meters (**private, never copy**) | tools/PowerPage.kt; Power.kt; OwnMeters.kt |

## Look and settings
| What | File |
|---|---|
| Settings: doors; pages with switches; Appearance; app icon | settings/SettingsPage.kt; OptPage.kt; LookPage.kt; FacePage.kt |
| Colours of the style, Light, Dark, glass (`tidy` = changes once, `look_v`) | look/Looks.kt; surfaces and shadows `core/Soft.kt`; glass under the finger `core/Lens.kt` |
| **Boxes** (64 dp box, line icon in its colour, name, small line) and which icon has which colour (`ink`) | look/Boxy.kt |
| **Sheet from below**: `row` (three in a row), `part` (headline, four in a row, `Sheet.Do` with a small line), `buttons` | look/Sheet.kt |
| Bar with the drop of glass; switch; movement; small parts | look/FloatBar.kt; SwitchView.kt; Motion.kt; Small.kt |
| All icons (`"name" ->`, drawn on 24 x 24) | `core/Icons.kt` |
| Shared: labels, buttons, cards, `Roll`, credit; window with headline and pages | `core/Core.kt` (`Ui`); `core/Host.kt` |

`core/` = `app/src/main/java/com/shad/syed/core/`.

## Data
Settings in prefs "mp" (`Api.sp`); Text to voice in files `m/voice` and prefs `voice_*`. What the old Telegram cloud left on a phone (`m/cloud`, `cloud_*`) is not touched. Hidden files lie on the phone storage in a folder of their own, not encrypted (the owner's choice).

## Traps
- A page scrolls in `Roll` or `LowList` (core/Core.kt), never in a plain ScrollView: that one is stuck when a page ends inside its bottom padding.
- `res/xml/net.xml` lets only named sites through; a new site needs a line there.
- Kotlin 1.9. A method named wait() clashes with Java. `fun x() = a; next` on one line does not parse. A local function hides one of the class with the same name.
- `com.shad.syed.core.Ui` and the Java `Ui` of this package have the same name: a file that uses the first one needs `import com.shad.syed.core.Ui`.
- A view that redraws forever (EarBars) must not stand in a window in a test: the build hangs.
- A phone's page clock must rest when the app is left (`PageClock` in start/App.kt), or the battery drains.
- Files of another app come with a permission that ends when its window closes: `ShareInActivity` stays open under the page it opened.
- Secure Folder: no app can look into it, open it or ask whether it is locked. The phone's share list is the only way in, and what goes in is a copy.

## Tests
`app/src/test/java/com/shad/photosearch/`, run in every build. SoftTest draws every page in light, dark and big letters. The test phone (branch `gallery-emu`) is used only when the owner asks.
