# CCTV: how to carry on (for Claude, Gemini and ChatGPT)

This is the one file of rules. An Android app (package `bd.shad.cctv`): live view, playback and fast downloads from Hikvision recorders, on their Wi-Fi and from far away through a second phone. Nothing else: he took phones as cameras and saved passwords out in 1.4. Its code is in `syed-cctv/`.
The owner writes in Bengali or in Bengali with English letters. Answer him in Bengali script, short, without technical words.

## Branches
- `cctv-dev`: work here. A push builds and tests, nothing reaches people.
- `cctv`: a push here RELEASES to every phone and to both stores. Only finished work, and only when the owner has asked for the update.
- Other branches are other apps. Do not touch them.

## A change, step by step
1. Read `syed-cctv/CODEMAP.md`, only the part you need. It names the file for every page, box and tool. Open that file and no others; do not read the whole app and do not rewrite what works.
2. New look or layout: show him a picture first, write the code after his yes. A bug or a clear small wish: do it at once.
3. Change the code on `cctv-dev`, commit, push. No Android tools are needed on your side: GitHub builds, signs and tests (about 6 minutes).
4. Read the result, no sign-in needed. It names its commit; wait until that is yours:
   `curl -sL https://github.com/SyedMDShad/2025/releases/download/cctv-work/build-result.txt`
   `result success` = good. Otherwise the errors stand below it: lines with `e:` name file and line, `TEST` names a test with its reason. Fix, push, read again. Never switch a test off to get through.
   Pictures of all pages: `pictures.tar.gz` at the same address. Look at the page you changed: nothing may be cut.
   `[phone]` in the commit message also starts the app on a test phone (`phone.tar.gz`); needed only when something at the start of the app changed.
   `[link]` tests two phones against each other (`link-result.txt`); always needed when a file in `link/` changed.
5. Keep `CODEMAP.md` true when a file is new, gone or renamed.

## Release
1. `syed-cctv/app/build.gradle.kts`: raise `versionName` by one: 1.3, 1.4 ... 1.9, 2.0. The inner number goes up by itself.
2. `syed-cctv/release-notes.md`: what is new, a few plain English sentences. People read it in the app and in the stores.
3. Push to `cctv-dev` and wait for `result success`. Then `git push origin cctv-dev:cctv`.
4. The rest runs by itself: build, tests, signing, start check, release `cctv-build-N`, the update inside the app, the phone store and the web store (the stores within an hour). If anything fails, or the version name is old, nothing goes out.

## Rules of the owner
- English in the app, simple words, no text or button cut off. Three styles (Soft, Soft glass, Neon), each light, dark or like the phone; Soft light is the start. Use the colours of `Tone` and the surfaces `raised` and `well`, never fixed colours.
- Every time is shown through `HM`, `DAY` and the others in `cctv/look/Times.kt`, so the 12 and 24 hour choice reaches it.
- In Settings the update stands first and his name last. No name of another app on a page, no symbol of one eye.
- Nobody may ever lose recorders, logins, times, downloads or settings with an update. Never rename or remove a key or a data file; read the old one and write the new one.
- Save battery: nothing runs in the background without need. "Run 24 hours" is only for the phone that stays at a recorder.
- It must work with a VPN on, without Shizuku and without port forwarding, and nothing in it may ever cost money. The free servers of iroh are the one exception he said yes to, only as the second way of the link. No account or server of someone else may be added without his yes.
- Add nothing he did not ask for; tell him first.

## Never
- This repository is public: no passwords, logins of recorders, serial numbers, tokens, keys, addresses, names of places or anyone's data in it. Tests and pictures use invented ones.
- The signing key is kept in a draft release named `cctv-signing-key`, seen only by the owner. GitHub signs with it by itself. Never publish, change or delete it. An app built anywhere else has another signature and cannot be installed over his.
- Never change anything on a recorder, and never try passwords in a row: it locks.
- No force push, and no deleting of branches or releases.
