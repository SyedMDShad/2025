# CCTV (app 29, joined with SYED Cam, app 22): code map

Branch `cctv`, folder `syed-cctv/`, package `bd.shad.cctv`. Open only the file named here.
All paths start at `app/src/main/java/bd/shad/`. Two parts: `cctv/` = the Hikvision recorders, `cam/` = a phone as a camera ("Phone cameras").

## Recorders (cctv/)
| What | File, function |
|---|---|
| Which page is open, home page, camera tiles, the "Phone cameras" row | MainActivity.kt: `Nav`, `App`, `HomeScreen`, `CamTile`, `PhoneCams` |
| Live and playback pages, picking a time to download | CamScreens.kt: `LiveScreen`, `PlaybackScreen` |
| Saved times | Notes.kt |
| Downloads: queue, speed, pieces, page | Downloads.kt; cutting: Cut.kt; into mp4: Remux.kt, RemuxService.kt |
| Google Drive upload | Drive.kt |
| Adding and editing recorders, pairing | SetupScreens.kt; finding on the Wi-Fi: Sadp.kt |
| Settings, sharing page | SettingsScreens.kt |
| Watching from far away (phone at the recorder shares it) | Remote.kt, ShareService.kt, KeepAlive.kt |
| Talking to the recorder | Isapi.kt (lists, search), Rtsp.kt and Player.kt (video), Snap.kt (tile pictures), Http.kt, Conn.kt (which way: Wi-Fi or remote) |
| Saved recorders and settings; passwords | Store.kt (preferences `cctv`); Vault.kt, Crypto.kt |
| In-app update, quiet update | Updater.kt (`busy()` says when it must wait) |
| Colours and parts | Theme.kt, Ui.kt |

## Phone cameras (cam/)
| What | File, function |
|---|---|
| Tabs and pages | MainActivity.kt: `App`, `Tab` |
| This phone as the camera: page; the work itself | CameraScreen.kt; CamService.kt (camera, night, motion), Recorder.kt (video files), AudioHub.kt, Engine.kt (finding motion and crying) |
| What other phones read from it | CamServer.kt |
| Watching other phones, adding one, alerts page | WatchScreens.kt; finding and talking: Net.kt; alerts in the background: ViewerService.kt |
| Recordings | ClipsScreen.kt, Clips.kt (files, loop deleting) |
| Settings of this part | SettingsScreen.kt; saved in Store.kt (`Prefs`, `Data`) |
| Copying from the old SYED Cam | Handover.kt (the other half: branch `cam`, HandoverProvider.kt) |
| Button that gets the last version of the old app | cam/OldApp.kt |

## Build and release
Push to `cctv` builds, checks that both parts open, and releases as tag `cctv-build-<run number>` in both stores. For a new version change: `versionName` in app/build.gradle.kts, the release `name:` in .github/workflows/syed-cctv.yml, and release-notes.md. `[no release]` in the commit message builds only.

## Traps
- The code number is the workflow run number; never start a new workflow file for it.
- "SYED Cam" in cam/CamServer.kt, cam/Net.kt and cam/CamService.kt is how two phones find each other. Changing it cuts off phones with the older app.
- Both parts have a `MainActivity`, `Net`, `Store.kt` and `SettingsScreen`; the package decides.
- Services and receivers are kept in app/proguard-rules.pro; a new one goes there too.
- RemuxService runs in its own process.
- The recorders themselves are never changed by the app.
