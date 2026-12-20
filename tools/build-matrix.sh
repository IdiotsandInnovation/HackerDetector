#!/usr/bin/env bash
# Builds one platform for a list of Minecraft versions, one Gradle invocation per version.
# usage: tools/build-matrix.sh <fabric|neoforge|legacyfabric> <version>...
# Logs go to build-logs/<platform>/<version>.log; prints one OK/FAIL line per version.
set -uo pipefail
cd "$(dirname "$0")/.."
platform=$1; shift
mkdir -p "build-logs/$platform"

# Mojang-named Minecraft jar for a version, from Fabric Loom's cache (build fabric first).
mc_jar() {
    local c="$HOME/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft"
    ls "$c"/minecraft-merged-deobf/"$1"/minecraft-merged-deobf-"$1".jar 2>/dev/null ||
        ls "$c"/minecraft-merged/"$1"-loom.mappings*/minecraft-merged-"$1"-loom.mappings*.jar 2>/dev/null | grep -v sources | head -1 | grep .
}
for v in "$@"; do
    log="build-logs/$platform/$v.log"
    if ./gradlew -p "$platform" build -Pmc="$v" --console=plain > "$log" 2>&1; then
        if grep -q "Cannot remap" "$log"; then
            echo "FAIL $platform $v: $(grep -m1 'Cannot remap' "$log")"
        elif [ "$platform" != legacyfabric ] && ! mcjar=$(mc_jar "$v"); then
            echo "FAIL $platform $v: no Mojang-named Minecraft jar found to verify mixins against"
        elif [ "$platform" != legacyfabric ] && ! python3 tools/verify_mixins.py "$platform/build/$v/pp/java" "$mcjar" >> "$log"; then
            echo "FAIL $platform $v: $(grep -m1 'MIXIN TARGET MISSING' "$log")"
        else
            echo "OK   $platform $v"
        fi
    else
        echo "FAIL $platform $v: $(grep -m1 -E 'error:|What went wrong' -A1 "$log" | tr '\n' ' ' | cut -c1-200)"
    fi
done
