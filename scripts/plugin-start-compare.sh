#!/usr/bin/env bash
# Plugin start comparison: every plugin of the pinned top list (scripts/internals-plugins.lock.json)
# that is new or got a new version since the last comparison starts once on Paper (nms/paper.txt)
# and once on Soulshale with the layer, one server at a time, with the plugins it needs from the
# jar cache; plugins enabled or not, errors, exceptions and warnings are compared
# (scripts/plugin_start_compare.py). Report in build/plugin-start/report.md, report.json and
# signals.tsv (the differences only Soulshale has, for soulshale-signal). Runs weekly on the test
# server after scripts/plugin-index-update.sh (soulshale-plugin-index.timer, installed by the core
# repository's scripts/testserver/provision.sh).
#   EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/plugin-start-compare.sh [options]
# Options: --layer <dir> (a built plugins/openbukkit, e.g. the release a Soulshale build pins;
# default: built here), --state <file> (default ~/.cache/soulshale/plugin-index/started.json),
# --previous <lock> (the first run compares what changed against it; default the last index run's
# build/plugin-index/previous-lock.json), --deadline <unix seconds>, --max <n>, --only <name,...>,
# --port <first of three ports> (default 30960), --watch <seconds> (default 30).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
host_server
: "${LOADBOT_BIN:?set LOADBOT_BIN to the loadbot binary of the Soulshale repository}"
LAYER=""
STATE="${PLUGIN_INDEX_STATE:-$HOME/.cache/soulshale/plugin-index}/started.json"
PREVIOUS="$BUILD/plugin-index/previous-lock.json"
ARGS=()
while (($# > 0)); do
    case "$1" in
        --layer) LAYER="$(realpath "$2")"; shift ;;
        --state) STATE="$2"; shift ;;
        --previous) PREVIOUS="$2"; shift ;;
        *) ARGS+=("$1") ;;
    esac
    shift
done
if [[ -z "$LAYER" ]]; then
    "$ROOT/scripts/build.sh" >/dev/null
    LAYER="$BUILD/dist/plugins/openbukkit"
fi
fetch_libraries
compile_java "$BUILD/classes/probe" "$CLASSPATH_LIBS" examples/probe/src
cp -r examples/probe/resources/. "$BUILD/classes/probe/"
"$JAR" --create --file "$BUILD/OpenBukkitProbe.jar" -C "$BUILD/classes/probe" .
fetch_minecraft
fetch_paper_jar
read -r MC_VERSION _ MC_SHA < <(grep -v '^#' nms/minecraft.txt)
exec python3 "$ROOT/scripts/plugin_start_compare.py" --server "$SERVER" \
    --loadbot "$(realpath "$LOADBOT_BIN")" --layer "$LAYER" --probe "$BUILD/OpenBukkitProbe.jar" \
    --paper "$PAPER_JAR" --mojang "$MC_VERSION" "$CACHE/minecraft/$MC_SHA/server.jar" \
    --java-home "$JAVA_HOME" --out "$BUILD/plugin-start" --cache "$CACHE" \
    --state "$STATE" --previous "$PREVIOUS" --gaps "$BUILD/internals/report.md" "${ARGS[@]}"
