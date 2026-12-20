#!/bin/bash
# 编译 tools/steel 下的全部客户端改造源码，并写回运行时 jar：
#   - net/minecraft/... 与 steel/client/...  -> client-srg.jar（运行时真正加载的客户端 jar）和 forge-client.jar（同步）
#   - org/ywzj/vehicle/mixin/client/Steel*   -> mods/ywzj_vehicle-1.20.1-0.6.2.1.jar
# 用法：tools/build_steel.sh [--no-install]
set -euo pipefail
MC="/Users/seavont/Desktop/钢铁战役"
J17="/Library/Java/JavaVirtualMachines/jdk-17.0.2.jdk/Contents/Home/bin"
BUILD="/tmp/steel-build"
CLIENT="$MC/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"
FORGE_CLIENT="$MC/libraries/net/minecraftforge/forge/1.20.1-47.4.29/forge-1.20.1-47.4.29-client.jar"
VEHICLE="$MC/mods/ywzj_vehicle-1.20.1-0.6.2.1.jar"

cd "$MC"

# 1) 从 launch.sh 提取运行时 classpath，再补上客户端 jar / mods / forge-client
PY=/Users/seavont/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/bin/python3
"$PY" - <<'EOF'
import re, os
mc = '/Users/seavont/Desktop/钢铁战役'
s = open(mc + '/launch.sh').read()
jars = []
for lst in re.findall(r"'([^']*libraries/[^']*\.jar[^']*)'", s):
    for j in lst.split(':'):
        j = j.strip()
        if j.endswith('.jar') and os.path.exists(j) and j not in jars:
            jars.append(j)
for e in [mc + '/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar',
          mc + '/libraries/net/minecraftforge/forge/1.20.1-47.4.29/forge-1.20.1-47.4.29-client.jar',
          mc + '/mods/ywzj_vehicle-1.20.1-0.6.2.1.jar',
          mc + '/mods/ywzj_rvp-1.20.1-1.0.0_preview_0.6.2.1-full.jar']:
    if e not in jars:
        jars.append(e)
open('/tmp/steel-cp.txt', 'w').write(':'.join(jars))
print('classpath jars:', len(jars))
EOF
CP="$(cat /tmp/steel-cp.txt)"

# 2) 编译
rm -rf "$BUILD"
mkdir -p "$BUILD/classes"
"$J17/javac" -encoding UTF-8 -proc:none -cp "$CP" -d "$BUILD/classes" $(find tools/steel -name '*.java' | sort) 2>&1 | grep -v 'Picked up JAVA_TOOL_OPTIONS' || true
if [ ! -f "$BUILD/classes/net/minecraft/client/gui/screens/TitleScreen.class" ]; then
  echo "compile failed" >&2; exit 1
fi
echo "compiled: $(find "$BUILD/classes" -name '*.class' | wc -l | tr -d ' ') classes"

# 3) 备份 + 写回 jar
BK="/tmp/steel-jar-backup-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$BK"
cp "$CLIENT" "$BK/client-srg.jar"; cp "$FORGE_CLIENT" "$BK/forge-client.jar"; cp "$VEHICLE" "$BK/ywzj_vehicle.jar"
echo "backup: $BK"

( cd "$BUILD/classes" && "$J17/jar" uf "$CLIENT" net steel )
( cd "$BUILD/classes" && "$J17/jar" uf "$FORGE_CLIENT" net steel )
( cd "$BUILD/classes" && "$J17/jar" uf "$VEHICLE" org )

# 4) 校验
echo "== verify client-srg"
unzip -l "$CLIENT" | grep -E 'screens/TitleScreen.class|screens/SteelMenuOverlayScreen.class|steel/client/BattleStarter.class'
echo "== verify vehicle mixins"
unzip -l "$VEHICLE" | grep -E 'SteelForgeHudMixin|SteelHudMixin' | head -3
echo "OK"
