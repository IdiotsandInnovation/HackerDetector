#!/usr/bin/env bash
# Runs the core tests, then builds every platform jar into ./dist.
# Each platform is its own Gradle build because they need different (incompatible) Loom/ModDev plugin versions.
set -euo pipefail
cd "$(dirname "$0")"
GRADLE="$PWD/gradlew"
mkdir -p dist

"$GRADLE" -p core test
for p in fabric-1.8.9 fabric-26.4 neoforge-26.4; do
    echo "=== $p"
    "$GRADLE" -p "$p" build
    cp "$p"/build/libs/hackerdetecter-*.jar dist/
done
rm -f dist/*-sources.jar
ls -1 dist
