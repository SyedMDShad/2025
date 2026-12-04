#!/bin/sh
# Builds "Syed AI.app" and SyedAI.dmg. Runs on macOS: sh mac/build.sh [version]
set -eu
cd "$(dirname "$0")/.."
VERSION="${1:-1.0.0}"
OUT=mac/out
APP="$OUT/dmg/Syed AI.app"
rm -rf "$OUT"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources/pc/ai" "$APP/Contents/Resources/apps" "$OUT/icon.iconset"
for arch in arm64 x86_64; do
  swiftc -O -target "$arch-apple-macos12.0" -framework AppKit -framework WebKit mac/SyedAI.swift -o "$OUT/SyedAI-$arch"
done
lipo -create "$OUT/SyedAI-arm64" "$OUT/SyedAI-x86_64" -output "$APP/Contents/MacOS/SyedAI"
cp pc/common.py "$APP/Contents/Resources/pc/"
cp pc/ai/server.py "$APP/Contents/Resources/pc/ai/"
cp -R apps/ai apps/common "$APP/Contents/Resources/apps/"
swift mac/icon.swift "$OUT/icon.png"
for s in 16 32 128 256 512; do
  sips -z $s $s "$OUT/icon.png" --out "$OUT/icon.iconset/icon_${s}x${s}.png" >/dev/null
  sips -z $((s * 2)) $((s * 2)) "$OUT/icon.png" --out "$OUT/icon.iconset/icon_${s}x${s}@2x.png" >/dev/null
done
iconutil -c icns "$OUT/icon.iconset" -o "$APP/Contents/Resources/icon.icns"
cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>Syed AI</string>
<key>CFBundleDisplayName</key><string>Syed AI</string>
<key>CFBundleIdentifier</key><string>com.saad.syedai</string>
<key>CFBundleExecutable</key><string>SyedAI</string>
<key>CFBundleIconFile</key><string>icon</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>$VERSION</string>
<key>CFBundleVersion</key><string>$VERSION</string>
<key>LSMinimumSystemVersion</key><string>12.0</string>
<key>NSHighResolutionCapable</key><true/>
<key>NSHumanReadableCopyright</key><string>Developed by Syed MD Shad</string>
<key>NSAppTransportSecurity</key><dict><key>NSAllowsLocalNetworking</key><true/></dict>
</dict></plist>
PLIST
codesign --force --sign - "$APP"
ln -s /Applications "$OUT/dmg/Applications"
hdiutil create -volname "Syed AI" -srcfolder "$OUT/dmg" -ov -format UDZO "$OUT/SyedAI.dmg"
