#!/bin/sh
# Builds dist/mods/headinglock/headinglock.jar against your Wurm Unlimited install.
# Usage: ./build.sh "/path/to/Wurm Unlimited/WurmLauncher"
set -e
WL="${1:?Pass the path to your WurmLauncher folder}"
CP="$WL/client-patched.jar:$WL/common.jar:$WL/modlauncher.jar:$WL/javassist.jar"
rm -rf build && mkdir -p build/classes dist/mods/headinglock
javac --release 8 -cp "$CP" -d build/classes $(find src/main/java -name '*.java')
jar cf dist/mods/headinglock/headinglock.jar -C build/classes .
echo "Built dist/mods/headinglock/headinglock.jar"
