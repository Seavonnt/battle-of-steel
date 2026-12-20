#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
ZIP="${1:-}"
if [ -z "$ZIP" ] || [ ! -f "$ZIP" ]; then
  echo "用法: tools/import_world.sh /path/to/world.zip"
  exit 1
fi
TMP=$(mktemp -d)
echo "[import] 解压 $ZIP"
unzip -q "$ZIP" -d "$TMP"
LEVEL=$(find "$TMP" -name level.dat -type f | head -1)
if [ -z "$LEVEL" ]; then echo "zip 里没有 level.dat"; exit 1; fi
WORLD=$(dirname "$LEVEL")
echo "[import] 世界目录: $WORLD"
SAVE="saves/钢铁战役"
if [ -d "$SAVE" ]; then
  rm -rf /tmp/steel_save_backup
  cp -R "$SAVE" /tmp/steel_save_backup
  echo "[import] 旧存档已备份到 /tmp/steel_save_backup"
fi
rm -rf "$SAVE"
mkdir -p saves
cp -R "$WORLD" "$SAVE"
# 保留战役数据包
if [ -d /tmp/steel_save_backup/datapacks ]; then
  cp -R /tmp/steel_save_backup/datapacks/. "$SAVE/datapacks/" 2>/dev/null || true
fi
/Users/seavont/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/bin/python3 - "$SAVE" <<'PY'
import sys, nbtlib
from nbtlib import Int, Float, Long
p=sys.argv[1]+'/level.dat'
f=nbtlib.File.load(p,gzipped=True); d=f['Data']
d['LevelName']=nbtlib.String('钢铁战役')
d['GameType']=Int(0)
d['allowCommands']=Int(0)
d['hardcore']=Int(0)
d['BorderCenterX']=Float(5000.0); d['BorderCenterZ']=Float(5000.0)
d['BorderSize']=Float(10000.0); d['BorderSizeLerpTarget']=Float(10000.0); d['BorderSizeLerpTime']=Long(0)
# 出生点用原作者世界出生点，不强行改到旧地图坐标
f.save(p)
print('[import] level.dat 已设生存/边界10000')
PY
echo "[import] 完成: $SAVE"
