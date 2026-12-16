#!/usr/bin/env bash
# Plugin index update: renews the pinned list of the most used plugins (scripts/internals-plugins.lock.json:
# the current top --top by downloads on Hangar, Modrinth and SpigotMC, each one's newest 26.x
# version with its SHA-256), downloads only the jars the persistent cache does not have yet (one
# request per site every few seconds, strictly one after the other; a site that answers 429, 403
# or a challenge is left alone for the rest of the run, see scripts/internals_scan.py), reruns the
# internals scan (scripts/internals-scan.sh) and compares everything with the last run: new and
# dropped plugins, new versions, new references, new and closed gaps.
#
# Output in build/plugin-index/: summary.md, previous-lock.json (the last run's list), signals.tsv (one line "<severity>\t<key>\t<title>\t<text>"
# when something changed, for soulshale-signal), progress.json (downloaded, cached, paid, manual,
# failed, remaining while the pinning runs). After a successful run the last run's state
# (--state, default ~/.cache/soulshale/plugin-index) is replaced by this one, and cached jars that
# are no longer pinned are deleted (old versions, plugins that dropped out; <cache>/manual/ stays).
# Fails (exit 3, with an error line in signals.tsv) when the cache is larger than --max-mb.
#
# It never commits or pushes: the renewed lock and scan stay in the working tree; a maintainer
# lands them (scripts/internals-scan.sh --write, gaps in scripts/internals-gaps.txt). Runs weekly
# on the test server (soulshale-plugin-index.timer, installed by the core repository's
# scripts/testserver/provision.sh), which sends signals.tsv to the signal inbox.
# Usage: scripts/plugin-index-update.sh [--top N] [--state DIR] [--max-mb N]
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
TOP=1000
STATE="${PLUGIN_INDEX_STATE:-$HOME/.cache/soulshale/plugin-index}"
MAX_MB=4096
while (($# > 0)); do
    case "$1" in
        --top) TOP="$2"; shift ;;
        --state) STATE="$2"; shift ;;
        --max-mb) MAX_MB="$2"; shift ;;
        *) echo "usage: $0 [--top N] [--state DIR] [--max-mb N]" >&2; exit 2 ;;
    esac
    shift
done
OUT="$BUILD/plugin-index"
rm -rf "$OUT" "$BUILD/internals/report.md" "$BUILD/internals/api-"*.tsv
mkdir -p "$OUT" "$STATE"

python3 scripts/internals_scan.py --cache "$CACHE" --out "$OUT" --pin "$TOP"
scripts/internals-scan.sh || true
if [[ ! -s "$BUILD/internals/report.md" || ! -s "$BUILD/internals/api-calls.tsv" ]]; then
    echo "the internals scan did not finish" >&2
    exit 1
fi

# The last run's state; the first run compares with the committed list and refs.
if [[ ! -f "$STATE/lock.json" ]]; then
    git show HEAD:scripts/internals-plugins.lock.json >"$STATE/lock.json" 2>/dev/null || echo '{}' >"$STATE/lock.json"
    cp scripts/internals-refs.txt "$STATE/refs.txt"
    fetch_libraries
    fetch_minecraft
    "$JAVA" scripts/InternalsScan.java check "$STATE/refs.txt" scripts/internals-gaps.txt \
        "$BUILD/classes/bukkit:$BUILD/classes/nms:$BUILD/classes/jvm:$CLASSPATH_LIBS:$CLASSPATH_MC" \
        "$STATE/report.md" >/dev/null || true
fi
python3 scripts/internals_scan.py --cache "$CACHE" --out "$OUT" --summary \
    --old-lock "$STATE/lock.json" --old-refs "$STATE/refs.txt" --old-report "$STATE/report.md" \
    --refs "$BUILD/internals/refs.txt" --report "$BUILD/internals/report.md" \
    --missing "$BUILD/internals/missing.tsv" --progress "$OUT/progress.json"

# The last run's list for scripts/plugin-start-compare.sh (its first run compares what changed since).
cp "$STATE/lock.json" "$OUT/previous-lock.json"
cp scripts/internals-plugins.lock.json "$STATE/lock.json"
cp "$BUILD/internals/refs.txt" "$STATE/refs.txt"
cp "$BUILD/internals/report.md" "$STATE/report.md"
cp "$BUILD/internals/api-gaps.tsv" "$STATE/api-gaps.tsv"
cp "$BUILD/internals/api-calls.tsv" "$BUILD/internals/api-gaps.tsv" "$OUT/"
if ! python3 scripts/internals_scan.py --cache "$CACHE" --out "$OUT" --clean --max-mb "$MAX_MB"; then
    printf 'error\tplugin-index:cache-cap\tPlugin index: the plugin cache is over its cap of %s MiB\tSee the log of the weekly run; raise --max-mb or delete %s/manual.\n' \
        "$MAX_MB" "${SOULSHALE_PLUGIN_CACHE:-$HOME/.cache/soulshale/plugins}" >>"$OUT/signals.tsv"
    exit 3
fi
