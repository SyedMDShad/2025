# Shad Apps

| App | Web | APK |
|---|---|---|
| ঘরের রিমাইন্ডার | apps/reminder | reminder.apk |
| মাদ্রাসা ম্যানেজমেন্ট | apps/madrasa | madrasa.apk |
| স্টোরেজ ক্লিনার | apps/cleaner | cleaner.apk |
| যাকাত ও কুরবানি | apps/zakat | zakat.apk |
| PC রিমোট | served by pc/remote/server.py (port 8765) | remote.apk |
| Syed's Personal AI | served by pc/ai/server.py (port 8766) | ai.apk, SyedAI.dmg (Mac) |

PC servers need only Python 3. Start with `start-windows.bat` or `start-mac-linux.command`; the address and token are printed.
`config.json` is created on first run and holds the token and API keys. Never commit it.
Do not expose these ports to the internet; use Tailscale for access from outside.

Developed by Syed MD Shad / Shad.Linux@Gmail.Com / +8801756684429

## Added later
- apps/learn, apps/hisab, apps/family (learn.apk, hisab.apk, family.apk)
- Madrasa: exam results and marksheet
- pc/reel/reel.py: 9:16 reel from your clips with captions (needs FFmpeg)
- apps/mahfil, apps/farm, apps/wiring, apps/content (matching APKs); shared list code in apps/common/crud.js
- apps/namaz — নামাজ শিক্ষা ও ইমামতি: full Quran (Arabic + Bangla), namaz, dua, jumma, khutba, imamati, bayan, tajweed, masail, prayer times, qibla, tasbih (namaz.apk)
- apps/editor — Syed ভিডিও এডিটর: CapCut-style free editor (timeline, split/trim, speed, filters, adjust, transitions, motion, text/stickers with animation, music, voice-over, PiP overlay with chroma key, subtitles SRT, blur background, export up to 2K/60fps to gallery) (editor.apk)
