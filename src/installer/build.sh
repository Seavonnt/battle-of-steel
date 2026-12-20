#!/bin/bash
# 构建 macOS 在线安装器（小体积 DMG，安装时自动从 GitHub Releases 下载游戏包）
set -euo pipefail
cd "$(dirname "$0")"
APP="安装钢铁战役.app"
OUT="build/$APP"
rm -rf build
mkdir -p "$OUT/Contents/MacOS" "$OUT/Contents/Resources/ui"
cp Info.plist "$OUT/Contents/Info.plist"
cp ui/index.html "$OUT/Contents/Resources/ui/index.html"
cp ../launcher/build/AppIcon.icns "$OUT/Contents/Resources/AppIcon.icns" 2>/dev/null || true
swiftc -O -framework AppKit -framework WebKit -framework CryptoKit -framework Security -o "$OUT/Contents/MacOS/SteelInstaller" InstallerApp.swift
codesign --force --deep --sign - "$OUT" >/dev/null 2>&1 || true
echo "built: $OUT"
