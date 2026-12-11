#!/usr/bin/env bash
# Plugin test: runs the most used Paper/Spigot plugins for Minecraft 26.x on Soulshale, one
# server per plugin, with a bot that joins, walks, chats and runs the plugins' commands
# (scripts/plugin_test.py). Report in build/plugin-test/report.md and report.json.
# Needs a Soulshale server binary and its load bot (tools/loadbot in the Soulshale repository), and
# SOULSHALE_EULA=true (you agree to the Minecraft EULA for the test servers):
#   SOULSHALE_EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/plugin-test.sh [options]
# Options (see scripts/plugin_test.py --help): --top <n> (default 100), --start <n> (skip the first n), --jobs <n> (servers at the
# same time, default 4), --only <name,...>, --combo <name,...>, --no-combos, --refresh (read the
# plugin lists again), --no-build (use the layer of the last build).
# Plugin jars are downloaded at test time into the cache and are never part of the repository.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
: "${SOULSHALE_BIN:?set SOULSHALE_BIN to the soulshale server binary}"
: "${LOADBOT_BIN:?set LOADBOT_BIN to the loadbot binary of the Soulshale repository}"
[[ "${SOULSHALE_EULA:-}" == true ]] || { echo "set SOULSHALE_EULA=true to agree to the Minecraft EULA for the test servers" >&2; exit 1; }
export SOULSHALE_EULA
# The layer's ABI checks (org.openbukkit.jvm.Native.CHECKS) on the test server.
export OPENBUKKIT_JVM_OPTIONS="${OPENBUKKIT_JVM_OPTIONS:-} -Dopenbukkit.abi.checks=true"
ARGS=()
BUILD_LAYER=1
for a in "$@"; do
    if [[ "$a" == --no-build ]]; then BUILD_LAYER=""; else ARGS+=("$a"); fi
done
if [[ -n "$BUILD_LAYER" || ! -d "$BUILD/dist/plugins/openbukkit" ]]; then
    "$ROOT/scripts/build.sh" >/dev/null
fi
fetch_libraries
compile_java "$BUILD/classes/probe" "$CLASSPATH_LIBS" examples/probe/src
cp -r examples/probe/resources/. "$BUILD/classes/probe/"
"$JAR" --create --file "$BUILD/OpenBukkitProbe.jar" -C "$BUILD/classes/probe" .
export JAVA_HOME
exec python3 "$ROOT/scripts/plugin_test.py" --server "$(realpath "$SOULSHALE_BIN")" \
    --loadbot "$(realpath "$LOADBOT_BIN")" --layer "$BUILD/dist/plugins/openbukkit" --probe "$BUILD/OpenBukkitProbe.jar" \
    --out "$BUILD/plugin-test" --cache "$CACHE" "${ARGS[@]}"
