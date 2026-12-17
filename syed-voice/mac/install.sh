#!/bin/bash
# Installs the SYED Voice laptop server on this Mac and starts it now and at every login.
# Folder: ~/SYED Voice Server  ·  Port 47900  ·  Log: ~/SYED Voice Server/server.log
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
DEST="$HOME/SYED Voice Server"
mkdir -p "$DEST"
cp "$HERE/syed_voice_server.py" "$DEST/"

# Kokoro needs Python 3.10 to 3.12.
PY=""
for c in python3.12 python3.11 python3.10 /opt/homebrew/bin/python3.12 /opt/homebrew/bin/python3.11 /usr/local/bin/python3.12; do
  if command -v "$c" >/dev/null 2>&1; then PY="$(command -v "$c")"; break; fi
done
if [ -z "$PY" ]; then
  if command -v brew >/dev/null 2>&1; then brew install python@3.12; PY="$(brew --prefix)/bin/python3.12"
  else echo "Need Python 3.10-3.12 (install Homebrew python@3.12 first)"; exit 1; fi
fi
echo "Using $PY"
command -v brew >/dev/null 2>&1 && (brew list espeak-ng >/dev/null 2>&1 || brew install espeak-ng) || true

"$PY" -m venv "$DEST/venv"
"$DEST/venv/bin/pip" install --upgrade pip
"$DEST/venv/bin/pip" install "kokoro>=0.9.4" soundfile numpy torch "transformers>=4.40" lameenc

cd "$DEST"
"$DEST/venv/bin/python" syed_voice_server.py --test   # downloads both models once, writes test-en.mp3 and test-bn.mp3

PLIST="$HOME/Library/LaunchAgents/bd.shad.voice.server.plist"
mkdir -p "$HOME/Library/LaunchAgents"
cat > "$PLIST" <<PL
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>bd.shad.voice.server</string>
  <key>ProgramArguments</key><array><string>$DEST/venv/bin/python</string><string>$DEST/syed_voice_server.py</string></array>
  <key>WorkingDirectory</key><string>$DEST</string>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>EnvironmentVariables</key><dict><key>PYTORCH_ENABLE_MPS_FALLBACK</key><string>1</string></dict>
  <key>StandardOutPath</key><string>$DEST/server.log</string>
  <key>StandardErrorPath</key><string>$DEST/server.log</string>
</dict></plist>
PL
launchctl unload "$PLIST" 2>/dev/null || true
launchctl load "$PLIST"
sleep 8
curl -s -H "X-Voice-Key: syed-voice-lan-8d41c7e2" "http://127.0.0.1:47900/ping" && echo
echo "Laptop address for the phone: $(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1):47900"
