#!/usr/bin/env bash
# Iris check: creates an Iris world with the previous layer release, reopens it with this build,
# generates chunks (with pyramids and ocean monuments), lets a bot walk and reload chunks, and
# fails on any ERROR or exception of Iris or the layer that Paper does not show for the same steps
# (scripts/iris_test.py), and when a server does not start, the bot does not join or Iris does not
# report its pack or world. Report in build/iris-test/report.md, logs next to it.
# Needs a Soulshale server binary and its load bot (tools/loadbot in the Soulshale repository), the
# Iris plugin jar, and SOULSHALE_EULA=true (you agree to the Minecraft EULA for the test servers):
#   SOULSHALE_EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> IRIS_JAR=<Iris jar> scripts/iris-test.sh [options]
# Options (see scripts/iris_test.py --help): --prev <layer version> (default 0.1.21, '' = this build),
# --no-paper, --paper <version>, --port <n> (and n+1 for Paper), --radius <blocks>, --no-build.
# The plugin jars and Paper are never part of the repository; Paper is downloaded into the cache.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
: "${SOULSHALE_BIN:?set SOULSHALE_BIN to the soulshale server binary}"
: "${LOADBOT_BIN:?set LOADBOT_BIN to the loadbot binary of the Soulshale repository}"
: "${IRIS_JAR:?set IRIS_JAR to the Iris plugin jar}"
[[ "${SOULSHALE_EULA:-}" == true ]] || { echo "set SOULSHALE_EULA=true to agree to the Minecraft EULA for the test servers" >&2; exit 1; }
export SOULSHALE_EULA
ARGS=()
BUILD_LAYER=1
for a in "$@"; do
    if [[ "$a" == --no-build ]]; then BUILD_LAYER=""; else ARGS+=("$a"); fi
done
if [[ -n "$BUILD_LAYER" || ! -d "$BUILD/dist/plugins/openbukkit" ]]; then
    "$ROOT/scripts/build.sh" >/dev/null
fi
exec python3 "$ROOT/scripts/iris_test.py" --server "$(realpath "$SOULSHALE_BIN")" \
    --loadbot "$(realpath "$LOADBOT_BIN")" --layer "$BUILD/dist/plugins/openbukkit" --iris "$(realpath "$IRIS_JAR")" \
    --java "$JAVA" --out "$BUILD/iris-test" --cache "$CACHE" "${ARGS[@]}"
