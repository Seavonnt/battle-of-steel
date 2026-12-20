#!/bin/bash
# 参考脚本：把当前游戏目录打成可上传 GitHub Releases 的分卷（需自行清理敏感配置）
set -euo pipefail
GAME="${1:-/Users/seavont/Desktop/钢铁战役}"
OUT="${2:-./out}"
VERSION="${3:-1.3.23}"
mkdir -p "$OUT"
STAGE="$(mktemp -d)"
rsync -a --exclude '/tools' --exclude '/logs' --exclude '/crash-reports' --exclude '/decompiled' --exclude '.DS_Store' \
  --exclude '/config/gzl_remember.txt' --exclude '/config/steel_username.txt' --exclude '/config/steel_profile.json' --exclude '/config/launcher.json' \
  --exclude '/usernamecache.json' --exclude '/usercache.json' --exclude '/ops.json' --exclude '/servers.dat' \
  --exclude '*.orig' --exclude '_bak' \
  "$GAME/" "$STAGE/钢铁战役/"
# 这里省略 runtime 复制与 saves 清理；实际发布请按 docs/RELEASE.md 执行
( cd "$STAGE" && zip -q -r -1 "$OUT/BattlesOfSteel-client-v$VERSION.zip" "钢铁战役" -x '*.DS_Store' )
split -b 1800m "$OUT/BattlesOfSteel-client-v$VERSION.zip" "$OUT/BattlesOfSteel-client-v$VERSION.zip.part"
( cd "$OUT" && shasum -a 256 BattlesOfSteel-client-v$VERSION.zip.part* > SHA256SUMS.txt )
rm -rf "$STAGE"
echo "done: $OUT"
