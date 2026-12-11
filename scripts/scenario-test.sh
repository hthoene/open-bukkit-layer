#!/usr/bin/env bash
# Scenario test: the core features of the most used plugins, the same scripted steps on Paper 26.3
# and on Soulshale with this layer, and what players and admins see compared (scripts/scenarios.py,
# scripts/scenario_test.py). Report in build/scenario-test/report.md and report.json.
# Needs a Soulshale server binary, its load bot (tools/loadbot, with --log-chat) and
# SOULSHALE_EULA=true (you agree to the Minecraft EULA for the test servers):
#   SOULSHALE_EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/scenario-test.sh [options]
# Options: --only <scenario,...>, --jobs <n> (scenarios at the same time, two servers each,
# default 3), --port <first port> (default 30900; uses up to 2 + 2 * jobs ports), --no-build,
# --suite (the fixed set of scripts/scenarios.py SUITE with the jars pinned in
# scripts/plugins.lock.json only, checksums verified; exits 1 unless every scenario passes),
# --pin (renews scripts/plugins.lock.json, see scripts/plugin_lock.py).
# Paper and the plugin jars are downloaded at test time into the cache, never into the repository.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
: "${SOULSHALE_BIN:?set SOULSHALE_BIN to the soulshale server binary}"
: "${LOADBOT_BIN:?set LOADBOT_BIN to the loadbot binary of the Soulshale repository}"
[[ "${SOULSHALE_EULA:-}" == true ]] || { echo "set SOULSHALE_EULA=true to agree to the Minecraft EULA for the test servers" >&2; exit 1; }
export SOULSHALE_EULA
PAPER_VERSION="${PAPER_VERSION:-26.3}"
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
# The local test plugins scenarios name as "local:<example>".
compile_java "$BUILD/classes/registries" "$CLASSPATH_LIBS" examples/registries/src
cp -r examples/registries/resources/. "$BUILD/classes/registries/"
mkdir -p "$BUILD/local-plugins"
"$JAR" --create --file "$BUILD/local-plugins/registries.jar" -C "$BUILD/classes/registries" .
compile_java "$BUILD/classes/packets" "$CLASSPATH_LIBS:$BUILD/classes/compat/protocollib" examples/packets/src
cp -r examples/packets/resources/. "$BUILD/classes/packets/"
"$JAR" --create --file "$BUILD/local-plugins/packets.jar" -C "$BUILD/classes/packets" .
# The newest stable Paper build of the version, checked by its SHA-256.
read -r PAPER_URL PAPER_SHA < <(curl -fsSL "https://fill.papermc.io/v3/projects/paper/versions/$PAPER_VERSION/builds/latest" \
    | python3 -c 'import json,sys; d=json.load(sys.stdin)["downloads"]["server:default"]; print(d["url"], d["checksums"]["sha256"])')
PAPER_JAR="$CACHE/paper/paper-$PAPER_SHA.jar"
if [[ ! -f "$PAPER_JAR" ]]; then
    mkdir -p "$CACHE/paper"
    curl -fsSL -o "$PAPER_JAR.part" "$PAPER_URL"
    [[ "$(sha256sum "$PAPER_JAR.part" | cut -d' ' -f1)" == "$PAPER_SHA" ]] || { rm -f "$PAPER_JAR.part"; echo "Paper download broken" >&2; exit 1; }
    mv "$PAPER_JAR.part" "$PAPER_JAR"
fi
CATALOGUE="$BUILD/plugin-test/catalogue.json"
exec python3 "$ROOT/scripts/scenario_test.py" --server "$(realpath "$SOULSHALE_BIN")" \
    --loadbot "$(realpath "$LOADBOT_BIN")" --layer "$BUILD/dist/plugins/openbukkit" --probe "$BUILD/OpenBukkitProbe.jar" --local "$BUILD/local-plugins" \
    --paper "$PAPER_JAR" --java-home "$JAVA_HOME" --catalogue "$CATALOGUE" \
    --out "$BUILD/scenario-test" --cache "$CACHE" "${ARGS[@]}"
