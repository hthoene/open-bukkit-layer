#!/usr/bin/env bash
# Host conformance test against a running server: builds the host conformance plugin
# (embedding/conformance, C), installs it as plugins/host-conformance/ into a new server folder,
# starts the host, waits until the plugin has run its cases, stops the host and reads the report
# (scripts/conformance_test.py). Report in build/conformance-test/conformance-report.txt.
# Needs a C compiler, the host (SERVER_CMD, see host_server in env.sh) and EULA=true (you agree to
# the Minecraft EULA for the test server):
#   EULA=true SERVER_CMD=<command> scripts/conformance-test.sh [--declared <file>] [--port <n>]
#   EULA=true SOULSHALE_BIN=<soulshale> scripts/conformance-test.sh
# --declared names the host's declaration (what it does not offer, see docs/embedding.md); with
# SOULSHALE_BIN it defaults to embedding/soulshale-declared.txt. Exits 1 unless the verdict is pass.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
host_server
E="$ROOT/embedding"
OUT="$BUILD/conformance-test"
rm -rf "$OUT"
mkdir -p "$OUT"
TARGET="$(cc -dumpmachine)"
LIBRARY="$(python3 -c 'import sys; print({"darwin": "libsoulshale_host_conformance.dylib", "win32": "soulshale_host_conformance.dll"}.get(sys.platform, "libsoulshale_host_conformance.so"))')"
# Hosts check the target triple of a plugin library; Rust spells the vendor of Linux "unknown".
TRIPLE="$(python3 -c 'import sys; t = sys.argv[1].split("-"); print("-".join([t[0], "unknown", *t[-2:]]) if len(t) >= 3 and t[-2] == "linux" else sys.argv[1])' "$TARGET")"
cc -std=c11 -Wall -Wextra -Werror -O1 -shared -fPIC -pthread -I"$E/include" -DSOUL_TARGET="\"$TRIPLE\"" \
    -o "$OUT/$LIBRARY" "$E/conformance/conformance.c"
ARGS=()
if [[ -n "${SOULSHALE_BIN:-}" && -z "${SERVER_CMD:-}" ]]; then
    ARGS+=(--declared "$E/soulshale-declared.txt")
fi
exec python3 "$ROOT/scripts/conformance_test.py" --server "$SERVER" --plugin "$OUT/$LIBRARY" \
    --manifest "$E/conformance/plugin.toml" --out "$OUT" "${ARGS[@]}" "$@"
