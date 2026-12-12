#!/usr/bin/env bash
# What Paper plugins cost on Soulshale through this layer (scripts/plugin_cost.py): RSS, cgroup
# memory and Java heap idle and with load bots, tick time (/tick query p50/p95) and the cost of a
# synchronous, cancellable event (EntityDamageEvent through Damageable.damage, VBench's
# `/vbench events`), for Soulshale without the layer, with the layer alone, with a typical plugin
# mix, and Paper with and without the mix; one server after the other on this machine.
# Report in build/plugin-cost/report.md and report.json.
#   EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/plugin-cost.sh [options]
# Options (see scripts/plugin_cost.py --help): --cases <bare,layer,mix,paper,paper-mix>,
# --steps <10,50>, --hold <s>, --mix <a,b>, --limit KEY=VALUE (systemd scope, repeatable),
# --weight <CPUWeight>, --heap <MiB>, --paper-heap <size>, --pressure-max <full avg10>, --repeat <n>,
# --port <first port>, --out <dir>, --no-build.
# Weak hardware, e.g.: --cases bare,mix --steps 10 --limit CPUQuota=100% --limit MemoryMax=1G
# --limit MemorySwapMax=0 --weight 10
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
host_server
: "${LOADBOT_BIN:?set LOADBOT_BIN to the loadbot binary of the Soulshale repository}"
ARGS=()
BUILD_LAYER=1
OUT="$BUILD/plugin-cost"
while (($#)); do
    case "$1" in
        --no-build) BUILD_LAYER="" ;;
        --out) OUT="$(realpath -m "$2")"; shift ;;
        *) ARGS+=("$1") ;;
    esac
    shift
done
if [[ -n "$BUILD_LAYER" || ! -d "$BUILD/dist/plugins/openbukkit" ]]; then
    "$ROOT/scripts/build.sh" >/dev/null
fi
fetch_libraries
compile_java "$BUILD/classes/probe" "$CLASSPATH_LIBS" examples/probe/src
cp -r examples/probe/resources/. "$BUILD/classes/probe/"
"$JAR" --create --file "$BUILD/OpenBukkitProbe.jar" -C "$BUILD/classes/probe" .
fetch_paper_jar
exec python3 "$ROOT/scripts/plugin_cost.py" --server "$SERVER" --loadbot "$(realpath "$LOADBOT_BIN")" \
    --layer "$BUILD/dist/plugins/openbukkit" --probe "$BUILD/OpenBukkitProbe.jar" --vbench-jar "$BUILD/dist/plugins/VBench.jar" \
    --paper "$PAPER_JAR" --paper-version "$PAPER_VERSION" --java-home "$JAVA_HOME" \
    --out "$OUT" --cache "$CACHE" "${ARGS[@]}"
