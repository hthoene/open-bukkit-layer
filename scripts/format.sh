#!/usr/bin/env bash
# Formats the hand-written Java sources with the pinned Palantir Java Format (scripts/java-tools.txt).
# With --check nothing is written: the files that are not formatted are listed and the check fails.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
fetch_java_tools
mode=(--replace)
if [[ "${1:-}" == --check ]]; then
    mode=(--dry-run --set-exit-if-changed)
fi
exports=()
for p in api code file parser tree util; do
    exports+=("--add-exports=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED")
done
mapfile -t files < <(java_sources)
if ! "$JAVA" -Xmx384m "${exports[@]}" -cp "$FORMAT_CP" com.palantir.javaformat.java.Main --palantir "${mode[@]}" "${files[@]}"; then
    echo "Java sources above are not formatted: run scripts/format.sh" >&2
    exit 1
fi
