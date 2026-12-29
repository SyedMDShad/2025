# CCTV: code map

Rules, branches and how to release: `/AGENTS.md`.

Read this first, then open only the file you need. Every page, box and tool has a file of its own.
Paths start at `syed-cctv/app/src/main/java/bd/shad/`. Two parts: `look/` = colours and controls, `cctv/` = everything else.

## Look: `look/`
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
| **Settings** | page/SettingsPage.kt (order of the cards); update: page/UpdateCard.kt; connection: page/ConnectionCard.kt; background noise: page/SoundCard.kt; background: page/BackgroundCard.kt; Drive: page/DrivePart.kt |
| Live, playback, line of the day | page/LivePage.kt, page/PlaybackPage.kt, page/Timeline.kt |
| Adding and changing a recorder, pairing, sharing this place | page/AddPage.kt, page/EditPage.kt, page/AddRemotePage.kt, page/SharePage.kt |
| Boxes | box/CalendarBox.kt (days with recordings), box/DownloadBox.kt (one clip), box/DestPick.kt (Phone or Drive), box/CamNameBox.kt, box/LoginBox.kt, box/KeepAliveSteps.kt |
| What is kept | data/Store.kt (recorders, links, settings), data/Site.kt, data/Notes.kt + data/TimeNote.kt (the list of times), data/Vault.kt + data/Crypto.kt (encrypted passwords and codes) |
| Downloads, the work | get/DownloadService.kt (the queue), get/PartRunner.kt (several parts at once, waits when the link drops), get/PartPlan.kt (cuts a clip into parts), get/PartGet.kt (how one part comes), get/PartFile.kt, get/Join.kt (parts to one video, no picture twice), get/Downloads.kt + get/Job.kt (the list), get/Drive.kt |
| Talking to the recorder | dvr/Dvr.kt (cameras, recordings), dvr/Http.kt, dvr/Auth.kt, dvr/RtspSession.kt (video), dvr/Voice.kt (its sound), dvr/Sadp.kt (finding it), dvr/LoginRunner.kt (tries passwords slowly) |
| Video | video/RtspPlayer.kt, video/VideoView.kt, video/Snap.kt + video/SnapView.kt (pictures), video/PsFrames.kt, video/Nal.kt, video/Remux.kt + video/RemuxService.kt (to MP4, in a process of its own) |
| Sound | sound/Sound.kt (kinds and their names), sound/SoundIn.kt (any kind to plain samples; sound/G711.kt, sound/G726.kt, sound/Frames.kt for AAC and MP2), sound/SoundLine.kt (keeps it beside the picture), sound/Quiet.kt (background noise), sound/Resample.kt, sound/SoundOut.kt (into the MP4), sound/Speaker.kt (heard while watching) |
| Connection | link/LinkKeeper.kt (watches the ways while the app is open), link/Conn.kt (Wi-Fi or from afar), link/Remote.kt (the one place that decides when a try goes out), link/Tunnel.kt (straight first, then over the server), link/Rtc.kt (the straight way), link/Middle.kt (the free servers of iroh), link/Pairing.kt (puts the recorders of a sharing phone on the first page), link/Signal.kt, link/Mailbox.kt (how two phones find each other) |
| The phone that shares its place | link/Relay.kt, link/ShareService.kt, link/ShareWatch.kt, link/BootReceiver.kt, link/KeepAlive.kt |
| Update from inside the app | update/Updater.kt, update/UpdateState.kt, update/UpdateReceivers.kt |

## Tests: `syed-cctv/app/src/test/java/bd/shad/cctv/`
| What | File |
|---|---|
| Every page as a picture, with invented data | PagesTest.kt |
| Downloads against a recorder made of code: speed, drops, exact joins | PartsTest.kt, FakeRecorder.kt |
| Kinds of sound, noise, holes; link codes out of any text | SoundTest.kt, CodeTest.kt |
| Clips with a beep every second, saved and measured on a test phone | sound/SoundCheck.kt, started by `ui-check.sh` (`[phone]`): `soundtest.txt` in phone.tar.gz |
| Sharing phone and watching phone against each other on a test phone, also with 1.2 and 1.4, with the straight way shut, and after an update | `syed-cctv/linktest/`; runs when the commit message holds `[link]` (about 40 minutes), result in `link-result.txt` beside build-result.txt. Needed when anything in link/ changed |

## Traps
- The free servers of iroh are for small use, with a limit that is not told. They come second, never first, and a refusal rests 5, 10, 30 minutes (link/Tunnel.kt). Never use anything there that costs money or needs an account.
- G.722.1 sound can't be read by any free code we may use; the app names it instead. G.726 exists here only with 2 to 4 bits.
- iroh and JNA are reached by names, so their lines in app/proguard-rules.pro must stay.
- The inner version number is the run number of the workflow; never start a new workflow file for it.
- The two phones meet through ntfy.sh, which takes about 250 notes a day and 60 requests in a row from one internet connection. Version 1.3 tried again every few seconds, used that up on both phones and then nothing could join. So no code but link/Remote.kt may decide to try again.
- Never change what is in a note, the topic or the labels of the channels (link/Signal.kt, Tunnel.kt, Relay.kt, data/Crypto.kt): the two phones may have different versions.
- A new service or receiver must also stand in app/proguard-rules.pro.
- A recorder locks after a few wrong passwords: never try passwords faster than dvr/LoginRunner.kt does.
- The recorders themselves are never changed by the app.
