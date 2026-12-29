# BD Map & Steps: how to carry on (for Claude, Gemini and ChatGPT)

This is the one file of rules. An Android app (package `bd.shad.map`): offline map of Bangladesh, buses and trains, tools, and a step counter. Its code is in `syed-map/`.
The owner writes in Bengali or in Bengali with English letters. Answer him in Bengali script, short, without technical words.

## Branches
- `map-dev`: work here. A push builds and tests, nothing reaches people.
- `map`: a push here RELEASES to every phone and to both stores. Only finished work, and only when the owner has asked for the update.
- Other branches are other apps. Do not touch them.

## A change, step by step
1. Read `syed-map/CODEMAP.md`, only the part you need. It names the file for every page, box and tool. Open that file and no others; do not read the whole app and do not rewrite what works.
2. New look or layout: show him a picture first, write the code after his yes. A bug or a clear small wish: do it at once.
3. Change the code on `map-dev`, commit, push. No Android tools are needed on your side: GitHub builds, signs and tests (about 6 minutes).
4. Read the result, no sign-in needed. It names its commit; wait until that is yours:
   `curl -sL https://github.com/SyedMDShad/2025/releases/download/map-work/build-result.txt`
   `result success` = good. Otherwise the errors stand below it: lines with `e:` name file and line, `FAILED` names a test. Fix, push, read again. Never switch a test off to get through.
   Pictures of all pages: `soft-pictures.tar.gz` at the same address. Look at the page you changed: nothing may be cut.
5. Keep `CODEMAP.md` true when a file is new, gone or renamed.

## Release
1. `syed-map/app/build.gradle.kts`: raise `versionName` by one: 1.5, 1.6 ... 1.9, 2.0. The inner number goes up by itself.
2. `syed-map/NOTES.md`: what is new, a few plain English sentences. People read it in the app and in the stores.
3. Push to `map-dev` and wait for `result success`. Then `git push origin map-dev:map`.
4. The rest runs by itself: build, tests, signing, release `map-build-N`, the update inside the app, the phone store and the web store (the stores within an hour). If the build or a test fails, or the version name is old, nothing goes out.

## Rules of the owner
- English in the app, simple words, no text or button cut off. Three styles (Soft, Soft glass, Neon), each dark and light: use the colours of `Ui` and `AppTheme.look`, never fixed ones.
- Nobody may ever lose steps, places, trips, settings or the downloaded map with an update. Never rename or remove a key or a data file; read the old one and write the new one.
- Save battery: nothing runs in the background without need. It must work with a VPN on, and without Shizuku.
- No daily goal, no big bars, no line through bars, no name of another app on a page, no symbol of one eye.
- His name stands only at the end of Settings (`creditView`). The small "© OpenStreetMap" on the map must stay.
- Add nothing he did not ask for; tell him first.

## Never
- This repository is public: no passwords, tokens, keys, home addresses or anyone's data in it.
- The signing key is kept in a draft release named `map-signing-key`, seen only by the owner. GitHub signs with it by itself. Never publish, change or delete it. An app built anywhere else has another signature and cannot be installed over his.
- No force push, and no deleting of branches or releases.
