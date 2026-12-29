# Gallery: how to carry on (for Claude, Gemini and ChatGPT)

This is the one file of rules. An Android app (package `com.shad.photosearch`): photos, albums, search inside pictures, photo and video editors, players, camera, recorder, files, notes, sending. Its code is in `photosearch/`.
The owner writes in Bengali or in Bengali with English letters. Answer him in Bengali script, short, without technical words.

## Branches
- `gallery-dev`: work here. A push builds and tests, nothing reaches people.
- `photosearch`: a push here RELEASES to every phone and to both stores. Only finished work, and only when the owner has asked for the update.
- Other branches are other apps. Do not touch them.

## A change, step by step
1. Read `photosearch/CODEMAP.md`, only the table you need. It names the file for every page, box and tool. Open that file and no others; do not read the whole app and do not rewrite what works.
2. New look or layout: show him a picture first, write the code after his yes. A bug or a clear small wish: do it at once.
3. Change the code on `gallery-dev`, commit, push. No Android tools are needed on your side: GitHub builds, signs and tests (about 12 minutes).
4. Read the result, no sign-in needed. It names its commit; wait until that is yours:
   `curl -sL "https://raw.githubusercontent.com/SyedMDShad/2025/shots-gallery-dev/build-result.txt?t=$(date +%s)"`
   `result success` = good. Otherwise the errors stand below it: lines with `e:` name file and line, `FAILED` names a test. Fix, push, read again. Never switch a test off to get through.
   Pictures of the pages lie beside it, for example `white-settings.png`, `dark-tools.png`, `bigfont-sheet-more.png` (branch `shots-gallery-dev`). Look at the page you changed: nothing may be cut.
5. A new page or tool gets a file of its own. Keep `CODEMAP.md` true when a file is new, gone or renamed.

## Release
1. `photosearch/VERSION`: this is the name of the next release. It must be one step above the last one: 1.8, 1.9, 2.0, 2.1. The inner number goes up by itself.
2. `photosearch/NOTES.md`: what is new, a few plain English sentences in ONE paragraph. People read it in the app and in the stores.
3. Push to `gallery-dev` and wait for `result success`. Then `git push origin gallery-dev:photosearch`.
4. The rest runs by itself: build, tests, signing, release `photosearch-v1.0.N`, the update inside the app, the phone store and the web store (the stores within an hour). If the build or a test fails, or the version name is old, nothing goes out.
5. The owner tries it on his phone. Tell him what could not be tried without a phone.

## Rules of the owner
- English in the app, simple words, no text or button cut off, also with big letters. The style is Soft, light and dark: boxes of `Boxy`, sheets of `Sheet`, colours of `Ui` and `AppTheme.look`, never fixed ones.
- The name is only "Gallery". No symbol of one eye. No name of another app of his on a page.
- Nobody may ever lose pictures, hidden files, notes, albums, people or settings with an update. Never rename or remove a key or a data file; read the old one and write the new one. Hidden files are not encrypted.
- Every delete is asked twice. A copy stands first when an edited picture is saved.
- Photos: newest first, by day, three in a row.
- Save battery: nothing runs in the background without need. It must work with a VPN on, and without Shizuku.
- His name stands only at the end of Settings (`creditView`), no list of others.
- Add nothing he did not ask for; tell him first.

## Never
- This repository is public: no passwords, tokens, keys, home addresses or anyone's data in it, in a commit message or in a picture. `tools/OwnMeters.kt` holds private numbers of the owner: do not open it, copy it or repeat it.
- The signing key is kept in a draft release named `gallery-signing-key`, seen only by the owner. GitHub signs with it by itself. Never publish, change or delete it. An app built anywhere else has another signature and cannot be installed over his.
- No force push, and no deleting of branches or releases.
