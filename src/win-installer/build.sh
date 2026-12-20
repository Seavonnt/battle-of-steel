#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/jdk-17.0.2.jdk/Contents/Home}"
mkdir -p build
"$JAVA_HOME/bin/javac" --release 17 -encoding UTF-8 -d build SteelWinInstaller.java
"$JAVA_HOME/bin/jar" cfe build/SteelInstaller.jar SteelWinInstaller -C build .
echo "built: build/SteelInstaller.jar"
