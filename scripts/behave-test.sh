#!/usr/bin/env bash
# Behaviour comparison with real Paper: the same scenarios, API calls and seeded random calls on
# Paper 26.3 and on Soulshale with this layer, every event, return value and state compared
# (scripts/behave_test.py, scenarios in scripts/behave_scenarios.py, measurement plugin in
# examples/behave). Report in build/behave-test/report.md and report.json.
# Needs a Soulshale server binary, its load bot (tools/loadbot) and SOULSHALE_EULA=true (you agree
# to the Minecraft EULA for the test servers):
#   SOULSHALE_EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/behave-test.sh [options]
# Options: --only <scenario,...> (only these scenarios), --only-fuzz <seed> (only this random seed),
# --no-scenarios (only the API battery and the random calls),
# --seed <first seed> (default 1), --seeds <count> (default 6), --calls <per seed> (default 400),
# --port <first port> (default 30880, uses two), --no-build.
# Paper is the build of the API version the layer is built against (bukkit/resources/libraries.txt),
# downloaded at test time into the cache. SOULSHALE_TEST_PRELOAD, if set, becomes LD_PRELOAD of the
# test servers and bots only (for example a library that blocks connections to other hosts).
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
fetch_minecraft
# Every event class of the API as a class literal in the plugin's jar: the layer subscribes to the
# server events of the classes it finds in plugin jars at load.
GEN="$BUILD/behave-gen/org/openbukkit/examples/behave"
rm -rf "$BUILD/behave-gen"
mkdir -p "$GEN"
API_JAR="$(tr ':' '\n' <<<"$CLASSPATH_LIBS" | grep '/paper-api-')"
{
    echo "package org.openbukkit.examples.behave;"
    echo "final class AllEvents {"
    echo "    static final Class<?>[] ALL = {"
    "$JAR" --list --file "$API_JAR" | grep -E 'Event\.class$' | grep -v '\$' | sort | sed 's/\.class$//; s#/#.#g; s/^/        /; s/$/.class,/'
    echo "    };"
    echo "    private AllEvents() {"
    echo "    }"
    echo "}"
} >"$GEN/AllEvents.java"
compile_java "$BUILD/classes/behave" "$CLASSPATH_LIBS" examples/behave/src "$BUILD/behave-gen"
cp -r examples/behave/resources/. "$BUILD/classes/behave/"
"$JAR" --create --file "$BUILD/OpenBukkitBehave.jar" -C "$BUILD/classes/behave" .
# The Paper build whose API the layer implements, checked by its SHA-256.
API="$(grep -oP '^io\.papermc\.paper:paper-api:\K\S+' bukkit/resources/libraries.txt)"
PAPER_VERSION="${API%%.build.*}"
PAPER_BUILD="$(sed -E 's/.*\.build\.([0-9]+).*/\1/' <<<"$API")"
read -r PAPER_URL PAPER_SHA < <(curl -fsSL "https://fill.papermc.io/v3/projects/paper/versions/$PAPER_VERSION/builds/$PAPER_BUILD" \
    | python3 -c 'import json,sys; d=json.load(sys.stdin)["downloads"]["server:default"]; print(d["url"], d["checksums"]["sha256"])')
PAPER_JAR="$CACHE/paper/paper-$PAPER_SHA.jar"
if [[ ! -f "$PAPER_JAR" ]]; then
    mkdir -p "$CACHE/paper"
    curl -fsSL -o "$PAPER_JAR.part" "$PAPER_URL"
    [[ "$(sha256sum "$PAPER_JAR.part" | cut -d' ' -f1)" == "$PAPER_SHA" ]] || { rm -f "$PAPER_JAR.part"; echo "Paper download broken" >&2; exit 1; }
    mv "$PAPER_JAR.part" "$PAPER_JAR"
fi
exec python3 "$ROOT/scripts/behave_test.py" \
    --server "$(realpath "$SOULSHALE_BIN")" --loadbot "$(realpath "$LOADBOT_BIN")" --layer "$BUILD/dist/plugins/openbukkit" \
    --probe "$BUILD/OpenBukkitBehave.jar" --paper "$PAPER_JAR" --java-home "$JAVA_HOME" \
    --out "$BUILD/behave-test" --cache "$CACHE" --preload "${SOULSHALE_TEST_PRELOAD:-}" \
    --mojang "$PAPER_VERSION" "$(find "$CACHE/minecraft/$(grep -v '^#' nms/minecraft.txt | cut -d' ' -f3)" -maxdepth 1 -name server.jar)" \
    "${ARGS[@]}"
