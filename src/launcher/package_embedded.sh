#!/bin/bash
# 后期构建：把干净客户端 payload 嵌入启动器 app，生成"启动器完整包"分卷（≤2 GiB/卷）。
# 用法：./package_embedded.sh [干净客户端目录] [输出目录] [版本号]
# 干净客户端目录默认 /tmp/steel_client_release/钢铁战役（由发布流程按 docs/RELEASE.md 清理生成）。
set -euo pipefail
cd "$(dirname "$0")"
GAME="${1:-/tmp/steel_client_release/钢铁战役}"
OUT="${2:-/Users/seavont/Desktop/钢铁战役-发布/启动器完整包}"
VERSION="${3:-1.3.23}"
APPNAME="钢铁战役启动器.app"
ZIPNAME="BattleOfSteel-launcher-v${VERSION}.zip"

[ -f "$GAME/launch_title.sh" ] || { echo "缺少干净客户端目录: $GAME"; exit 1; }
echo "[1/5] 构建启动器（小体积，仅 UI）..."
./build.sh >/dev/null
echo "[2/5] 嵌入客户端 payload（MC/Forge/Mod/资源/光影/配置；不含启动器本身与工具/日志）..."
WORK="$(mktemp -d)"
cp -R "build/$APPNAME" "$WORK/"
mkdir -p "$WORK/$APPNAME/Contents/Resources/game"
rsync -a --exclude "$APPNAME/" --exclude '启动钢铁战役.command' --exclude 'runtime/' --exclude '.DS_Store' \
  --exclude 'save_backups/' --exclude 'mapbake/' --exclude 'limitless_vehicle_backup/' \
  "$GAME/" "$WORK/$APPNAME/Contents/Resources/game/"
echo "[3/5] 重新签名..."
codesign --force --deep --sign - "$WORK/$APPNAME" >/dev/null 2>&1 || true
echo "[4/5] 打 zip（UTF-8 文件名）..."
mkdir -p "$OUT"
rm -f "$OUT/$ZIPNAME" "$OUT/$ZIPNAME".part*
python3 - "$WORK" "$OUT/$ZIPNAME" <<'PY'
import sys, os, zipfile, time
root, out = sys.argv[1], sys.argv[2]
t=time.time(); n=0
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=1,allowZip64=True) as z:
    for base, dirs, files in os.walk(root):
        dirs[:] = sorted(d for d in dirs if d != '.DS_Store')
        for f in sorted(files):
            if f == '.DS_Store': continue
            full=os.path.join(base,f)
            if not os.path.isfile(full): continue
            z.write(full, os.path.relpath(full, root)); n+=1
print('zip entries', n, 'sec', int(time.time()-t))
PY
echo "[5/5] 分卷（1.8 GiB）+ 校验..."
( cd "$OUT" && split -b 1800m "$ZIPNAME" "$ZIPNAME.part" && shasum -a 256 "$ZIPNAME".part* > SHA256SUMS.txt )
rm -rf "$WORK"
echo "done: $OUT"
ls -lh "$OUT/$ZIPNAME".part*
