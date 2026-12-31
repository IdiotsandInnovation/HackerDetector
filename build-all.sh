#!/usr/bin/env bash
# Runs the core tests, builds every platform for every Minecraft version, verifies mixin targets,
# and packages the jars into dist/ (consecutive versions with identical classes share one jar).
#
#   ./build-all.sh                 everything
#   ./build-all.sh fabric 1.20.1   one platform, selected versions
set -euo pipefail
cd "$(dirname "$0")"
. tools/versions.sh

./gradlew -p core test -q

if [ $# -ge 1 ]; then
    platforms=$1; shift
    override="$*"
else
    platforms="legacyfabric fabric neoforge" # fabric before neoforge: its Minecraft jars are used to verify mixins
    override=""
fi

rm -rf dist
status=0
for p in $platforms; do
    case $p in
        legacyfabric) versions=$LEGACY_VERSIONS ;;
        fabric) versions=$FABRIC_VERSIONS ;;
        neoforge) versions=$NEOFORGE_VERSIONS ;;
        *) echo "unknown platform $p"; exit 2 ;;
    esac
    [ -n "$override" ] && versions=$override
    out=$(tools/build-matrix.sh "$p" $versions | tee /dev/stderr)
    if grep -q '^FAIL' <<< "$out"; then status=1; fi
    python3 tools/package.py "$p" $versions || status=1
done
ls -1 dist
exit $status
