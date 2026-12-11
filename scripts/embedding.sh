#!/usr/bin/env bash
# Hosts in other languages (embedding/): generates each language's bindings from
# embedding/include/soulshale.h with its standard tool (Go: cgo, C#: ClangSharp, Java: jextract,
# Python: cffi, TypeScript: koffi declarations through pycparser), builds the example plugin
# embedding/hello and runs every example host against it. Each host must log the plugin's hooks
# in order and stop cleanly. The header itself is checked by the quick check (bindgen --check).
# Needs cc, clang, go, dotnet with ClangSharpPInvokeGenerator, jextract, python3 with cffi and
# pycparser, node 22.18+ and npm (each overridable: GO, DOTNET, CLANGSHARP, JEXTRACT, NODE, NPM).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
GO="${GO:-go}" DOTNET="${DOTNET:-dotnet}" CLANGSHARP="${CLANGSHARP:-ClangSharpPInvokeGenerator}"
JEXTRACT="${JEXTRACT:-jextract}" NODE="${NODE:-node}" NPM="${NPM:-npm}"
for tool in cc clang "$GO" "$DOTNET" "$CLANGSHARP" "$JEXTRACT" python3 "$NODE" "$NPM"; do
    command -v "$tool" >/dev/null || { echo "embedding: $tool is missing (see the header of $0)" >&2; exit 1; }
done
export DOTNET_CLI_TELEMETRY_OPTOUT=1 DOTNET_NOLOGO=1
E="$ROOT/embedding"
OUT="$BUILD/embedding"
mkdir -p "$OUT"
HEADER="$E/include/soulshale.h"
PLUGIN="$OUT/$(python3 -c 'import sys; print({"darwin": "libhello.dylib", "win32": "hello.dll"}.get(sys.platform, "libhello.so"))')"
cc -std=c11 -Wall -Werror -shared -fPIC -I"$E/include" -o "$PLUGIN" "$E/hello/hello.c"

expected="[plugin 1] hello from load
[plugin 1] data folder: plugins/hello/
[plugin 1] enabled
[plugin 1] disabled
host stopped"
status=0
run() {
    local lang="$1" output
    shift
    if output="$("$@" 2>&1)" && [[ "$output" == "$expected" ]]; then
        echo "embedding: $lang host ok"
    else
        printf 'embedding: the %s host failed:\n%s\n' "$lang" "$output" >&2
        status=1
    fi
}

# Python: an out-of-line cffi module in ABI mode (no C compiler at run time).
rm -rf "$E/python/generated"
python3 "$E/generate.py" python "$HEADER" "$E/python/generated" >/dev/null
run Python python3 "$E/python/example.py" "$PLUGIN"

# TypeScript: koffi declarations, run with Node's type stripping.
rm -rf "$E/typescript/generated"
python3 "$E/generate.py" typescript "$HEADER" "$E/typescript/generated"
(cd "$E/typescript" && "$NPM" ci --no-audit --no-fund --silent)
run TypeScript bash -c 'cd "$1" && "$2" example.ts "$3"' _ "$E/typescript" "$NODE" "$PLUGIN"

# Go: cgo reads the header itself.
(cd "$E/go" && test -z "$(gofmt -l .)" && "$GO" vet ./... && "$GO" build -o "$OUT/go-example" ./example) || status=1
run Go "$OUT/go-example" "$PLUGIN"

# C#: P/Invoke records and function pointers from ClangSharp.
rm -rf "$E/csharp/generated"
mkdir -p "$E/csharp/generated"
"$CLANGSHARP" -x c -f "$HEADER" -o "$E/csharp/generated/Soulshale.cs" -n OpenBukkit.Native -m SoulNative \
    -l soulshale -c codegen=default file=single types=unix -g macro-bindings -rd "$(clang -print-resource-dir)" >/dev/null
"$DOTNET" build "$E/csharp/Example" -c Release -v q -nologo -o "$OUT/csharp" >/dev/null || status=1
run 'C#' "$DOTNET" "$OUT/csharp/Example.dll" "$PLUGIN"

# Java: jextract's FFM bindings, compiled with the layer's Java checks (Error Prone).
rm -rf "$E/java/generated"
"$JEXTRACT" --output "$E/java/generated" -t org.openbukkit.embed.ffi "$HEADER" 2>&1 | grep -v ': warning: Skipping' || true
fetch_java_tools
JAVA_ANALYSIS=1 compile_java "$OUT/java" "" "$E/java/generated" "$E/java/src"
run Java "$JAVA" --enable-native-access=ALL-UNNAMED -cp "$OUT/java" org.openbukkit.embed.Example "$PLUGIN"

exit $status
