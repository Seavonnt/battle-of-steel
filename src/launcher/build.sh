#!/bin/bash
set -e
cd "$(dirname "$0")"
echo "[1/4] compiling launcher..."
mkdir -p build
swiftc -O -parse-as-library -target arm64-apple-macosx14.0 -framework AppKit -framework WebKit -o build/SteelLauncher LauncherApp.swift
echo "[2/4] assembling app bundle..."
APP="build/钢铁战役启动器.app"
rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources/ui"
cp build/SteelLauncher "$APP/Contents/MacOS/SteelLauncher"
cp Info.plist "$APP/Contents/Info.plist"
cp ui/index.html "$APP/Contents/Resources/ui/index.html"
if [ -f build/AppIcon.icns ]; then cp build/AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"; fi
codesign --force --deep --sign - "$APP" >/dev/null 2>&1 || true
echo "[3/4] installing into game folder..."
GAME="/Users/seavont/Desktop/钢铁战役"
rm -rf "$GAME/钢铁战役启动器.app"
cp -R "$APP" "$GAME/钢铁战役启动器.app"
echo "[4/4] desktop shortcut..."
DESK="/Users/seavont/Desktop/钢铁战役启动器.app"
rm -rf "$DESK"
ln -sfn "$GAME/钢铁战役启动器.app" "$DESK"
echo "done: $GAME/钢铁战役启动器.app"
