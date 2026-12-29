# CCTV: code map

Rules, branches and how to release: `/AGENTS.md`.

Read this first, then open only the file you need. Every page, box and tool has a file of its own.
Paths start at `syed-cctv/app/src/main/java/bd/shad/`. Three parts: `look/` = colours and controls for the whole app, `cctv/` = the recorders (DVR), `cam/` = a phone as a camera ("Phone cameras", once an app of its own).

## Look, for both parts: `look/`
| What | File |
|---|---|
| Colours of Soft, Soft glass and Neon, light and dark; which one is chosen (`Style`), names for them (`Tone`) | Style.kt |
| 12 or 24 hours (`Clock`), one way to write a time (`Shown`) | Clock.kt |
| Drawing of raised and recessed surfaces with their shadows | Soft.kt |
| Modifiers for them: `raised` (a button, a card), `well` (holds something); `OnVideo` = plain dark glass over a video | Surfaces.kt |
| Row of choices `Segments`, `SoftSwitch`, `Tick`, `Choice`, progress `Line` | Controls.kt |
| Wheel to turn | Wheel.kt |
| Bar at the bottom, also as frosted glass | Tabs.kt |
| Letters (Inter), Material colours | SoftTheme.kt; signs of the phone at the top: Bars.kt |

## Recorders: `cctv/`
| What | File |
|---|---|
| Which page is open (`Page`, `Nav`), the frame with the bar | Nav.kt, App.kt; start of the app: MainActivity.kt; note after a crash: CctvApp.kt |
| Cards, title bar, rows, buttons, fields; times and lengths as text | look/Cards.kt, look/Buttons.kt, look/Times.kt, look/Theme.kt |
| **Cameras** (first page) | page/HomePage.kt; one camera: page/CamTile.kt; picture of the link: page/LinkStrip.kt; without a recorder: page/HomeEmpty.kt |
| **Times** (the list to download) | page/TimesPage.kt; one camera with its times: page/TimeGroup.kt; new or change: page/TimeEditPage.kt; date row, From and To: box/FromTo.kt; wheels: box/TimePick.kt |
| **Downloads** | page/DownloadsPage.kt; running, paused, failed: page/JobCard.kt; done: page/DoneRow.kt |
| **Settings** | page/SettingsPage.kt (order of the cards); update: page/UpdateCard.kt; connection: page/ConnectionCard.kt; background: page/BackgroundCard.kt; Drive: page/DrivePart.kt; passwords: page/PasswordsCard.kt |
| Live, playback, line of the day | page/LivePage.kt, page/PlaybackPage.kt, page/Timeline.kt |
| Adding and changing a recorder, pairing, sharing this place | page/AddPage.kt, page/EditPage.kt, page/AddRemotePage.kt, page/SharePage.kt |
| Boxes | box/CalendarBox.kt (days with recordings), box/DownloadBox.kt (one clip), box/DestPick.kt (Phone or Drive), box/CamNameBox.kt, box/LoginBox.kt, box/KeepAliveSteps.kt |
| What is kept | data/Store.kt (recorders, links, settings), data/Site.kt, data/Notes.kt + data/TimeNote.kt (the list of times), data/Vault.kt + data/Crypto.kt (encrypted passwords and codes) |
| Downloads, the work | get/DownloadService.kt (the queue), get/PartRunner.kt (several parts at once, waits when the link drops), get/PartPlan.kt (cuts a clip into parts), get/PartGet.kt (how one part comes), get/PartFile.kt, get/Join.kt (parts to one video, no picture twice), get/Downloads.kt + get/Job.kt (the list), get/Drive.kt |
| Talking to the recorder | dvr/Dvr.kt (cameras, recordings), dvr/Http.kt, dvr/Auth.kt, dvr/RtspSession.kt (video), dvr/Sadp.kt (finding it), dvr/LoginRunner.kt (tries passwords slowly) |
| Video | video/RtspPlayer.kt, video/VideoView.kt, video/Snap.kt + video/SnapView.kt (pictures), video/PsFrames.kt, video/Nal.kt, video/Remux.kt + video/RemuxService.kt (to MP4, in a process of its own) |
| Connection | link/LinkKeeper.kt (keeps and rejoins while the app is open), link/Conn.kt (Wi-Fi or from afar), link/Remote.kt, link/Tunnel.kt, link/Rtc.kt, link/Signal.kt, link/Mailbox.kt (how two phones find each other) |
| The phone that shares its place | link/Relay.kt, link/ShareService.kt, link/ShareWatch.kt, link/BootReceiver.kt, link/KeepAlive.kt |
| Update from inside the app | update/Updater.kt, update/UpdateState.kt, update/UpdateReceivers.kt |

## Phone cameras: `cam/`
| What | File |
|---|---|
| Tabs and pages | App.kt, MainActivity.kt |
| Cards, buttons, colours over a video, times | look/ |
| This phone as the camera | page/CameraPage.kt, page/SetupCamera.kt, page/RunningCamera.kt; the work: camera/CamService.kt, camera/Recorder.kt, camera/Motion.kt, camera/Engine.kt; sound/ |
| Watching other phones | page/WatchPage.kt, page/LiveViewPage.kt, page/AddCameraPage.kt, page/RemoteClipsPage.kt, page/RemoteEventsPage.kt; net/ |
| Recordings | page/ClipsPage.kt, page/PlayerPage.kt, data/Clips.kt |
| Settings of this part | page/SettingsPage.kt, page/ModeSettingsPage.kt, data/Prefs.kt, data/Data.kt |
| Copying from the old separate app | data/Handover.kt, data/OldApp.kt, page/HandoverNote.kt |

## Tests: `syed-cctv/app/src/test/java/bd/shad/cctv/`
| What | File |
|---|---|
| Every page as a picture, with invented data | PagesTest.kt |
| Downloads against a recorder made of code: speed, drops, exact joins | PartsTest.kt, FakeRecorder.kt |

## Traps
- The inner version number is the run number of the workflow; never start a new workflow file for it.
- "SYED Cam" in cam/net and cam/camera is how two phones find each other. Changing it cuts off phones with an older version.
- Both parts have `MainActivity`, `Net`, `App`, `GhostButton`, `SettingsScreen`; the package decides.
- A new service or receiver must also stand in app/proguard-rules.pro.
- A recorder locks after a few wrong passwords: never try passwords faster than dvr/LoginRunner.kt does.
- The recorders themselves are never changed by the app.
