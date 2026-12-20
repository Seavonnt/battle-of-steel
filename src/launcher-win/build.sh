#!/bin/bash
# 构建 Windows 启动器（Java 17，无外部依赖）：生成 SteelLauncher.jar
set -euo pipefail
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/jdk-17.0.2.jdk/Contents/Home}"
mkdir -p build
"$JAVA_HOME/bin/javac" --release 17 -encoding UTF-8 -d build SteelLauncher.java
"$JAVA_HOME/bin/jar" cfe build/SteelLauncher.jar SteelLauncher -C build .
echo "built: build/SteelLauncher.jar"
