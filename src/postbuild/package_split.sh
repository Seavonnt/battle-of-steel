#!/bin/bash
# 后期构建 · 启动器与游戏本体解压重组（不重新编译游戏）
# 输入：
#   MAC_FULL_APP=/tmp/steel_embedded/钢铁战役启动器.app   （完整内嵌启动器，含 Contents/Resources/game）
#   WIN_FULL_DIR=/tmp/steel_client_win/钢铁战役          （完整 Windows 文件夹，含启动器+游戏+runtime）
#   OUT=/Users/seavont/Desktop/GZL index/downloads
# 输出：mac/win 各自的 launcher 与 game 文件 + SHA256SUMS/manifest（实际文件名见 downloads/README.md）
# 说明：本脚本展示拆分步骤；游戏 jar 不重新编译，仅从成品目录拆出/重打包。启动器使用带分离模式支持的新源码构建。
set -euo pipefail
MAC_FULL_APP="${MAC_FULL_APP:-/tmp/steel_embedded/钢铁战役启动器.app}"
WIN_FULL_DIR="${WIN_FULL_DIR:-/tmp/steel_client_win/钢铁战役}"
OUT="${OUT:-/Users/seavont/Desktop/GZL index/downloads}"
split_build="${SPLIT_BUILD:-/tmp/split_build}"
mkdir -p "$split_build/mac" "$split_build/win" "$OUT/mac" "$OUT/win"

# macOS：从内嵌 app 的 Resources/game 拆出游戏本体；启动器 app 去掉 game 后配上分离模式 Info.plist 并打 DMG
python3 - "$MAC_FULL_APP/Contents/Resources/game" "$split_build/BattleOfSteel-game-macos-v1.3.23.zip" <<'PY'
import os, sys, zipfile
root, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=1, allowZip64=True) as z:
    for base, dirs, files in os.walk(root):
        dirs[:] = sorted(d for d in dirs if d != '.DS_Store')
        for f in sorted(files):
            if f == '.DS_Store': continue
            full = os.path.join(base, f)
            if os.path.isfile(full): z.write(full, os.path.relpath(full, root))
PY

# Windows：从完整文件夹拆出游戏（去掉启动器 jar/bat/启动器说明/runtime）
python3 - "$WIN_FULL_DIR" "$split_build/BattleOfSteel-game-win-v1.3.23.zip" <<'PY'
import os, sys, zipfile
root, out = sys.argv[1], sys.argv[2]
skip = {'SteelLauncher.jar','SteelLauncher.bat','start.bat','启动钢铁战役.bat','direct_start.bat','runtime','README-Windows.txt'}
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=1, allowZip64=True) as z:
    for base, dirs, files in os.walk(root):
        if os.path.relpath(base, root) == '.': dirs[:] = sorted(d for d in dirs if d not in ('runtime','.DS_Store'))
        else: dirs[:] = sorted(d for d in dirs if d != '.DS_Store')
        for f in sorted(files):
            if f == '.DS_Store': continue
            full = os.path.join(base, f); rel = os.path.relpath(full, root)
            if rel in skip: continue
            z.write(full, rel)
PY

echo "已完成拆分打包；启动器 DMG/zip 用带分离模式的新构建，配合 downloads/README.md 文件名放到 $OUT。"
echo "下一步：计算 SHA256、写 manifest，并同步 downloads/ + 官网 + server/server.py 到服务器。"
