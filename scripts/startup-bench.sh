#!/usr/bin/env bash
# Startup time with a fixed set of popular plugins (scripts/startup_bench.py): first starts
# (without the JVM class cache) and second starts (with it), median of several each, with limits
# that fail the run. Report in build/startup-bench/report.md and report.json.
# Needs the host (SERVER_CMD, see host_server in env.sh) and EULA=true:
#   EULA=true SOULSHALE_BIN=<soulshale> scripts/startup-bench.sh [options]
# Options (see scripts/startup_bench.py --help): --runs <n> (default 3), --max-first <s>,
# --max-second <s>, --plugins <name,...> (of scripts/plugins.lock.json), --no-build.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
host_server
ARGS=()
BUILD_LAYER=1
for a in "$@"; do
    if [[ "$a" == --no-build ]]; then BUILD_LAYER=""; else ARGS+=("$a"); fi
done
if [[ -n "$BUILD_LAYER" || ! -d "$BUILD/dist/plugins/openbukkit" ]]; then
    "$ROOT/scripts/build.sh" >/dev/null
fi
export JAVA_HOME
exec python3 "$ROOT/scripts/startup_bench.py" --server "$SERVER" --layer "$BUILD/dist/plugins/openbukkit" \
    --cache "$CACHE" --java-home "$JAVA_HOME" --out "$BUILD/startup-bench" "${ARGS[@]}"
