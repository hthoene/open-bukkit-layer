#!/usr/bin/env bash
# Quick check (format and lint): Rust format and clippy, generated bindings up to date, no
# hand-written ABI record positions, no two-letter ABI name prefix, Java compiles without
# warnings and passes Error Prone's error checks, Java is formatted (scripts/format.sh) and keeps the
# size limits (scripts/checkstyle.xml), API signatures match, Paper's additions to Mojang's
# classes are built or listed.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
python3 scripts/provenance.py headers
# Java format and size limits run next to the rest; their results are awaited at the end.
mkdir -p "$BUILD"
fetch_java_tools
bash scripts/format.sh --check &
format_check=$!
find bukkit nms openbukkit-jvm/java compat examples scripts -name '*.java' -print0 \
    | xargs -0 "$JAVA" -jar "$CHECKSTYLE_JAR" -c scripts/checkstyle.xml >"$BUILD/checkstyle.log" 2>&1 &
size_check=$!
JAVA_ANALYSIS=1
bash scripts/names.sh
cargo fmt --all -- --check
cargo clippy --workspace --all-targets -- -D warnings
cargo run -q -p openbukkit-jvm --bin openbukkit-jvm-bindgen -- --check openbukkit-jvm/java/src
python3 scripts/abi_offsets.py
fetch_libraries
fetch_minecraft
compile_java "$BUILD/check/jvm" "" openbukkit-jvm/java/src
compile_java "$BUILD/check/nms" "$CLASSPATH_LIBS:$CLASSPATH_MC" nms/src nms/test
# Paper's additions to Mojang's classes: NMS mode builds each one or lists it as open, and every
# member it adds resolves (Paper's signature, existing targets).
fetch_paper
"$JAVA" scripts/PaperAdditions.java "$PAPER_SERVER_JAR" "$MC_SERVER_JAR" "$BUILD/check/nms" nms/paper-additions.txt
compile_java "$BUILD/check/bukkit" "$BUILD/check/jvm:$BUILD/check/nms:$CLASSPATH_LIBS:$CLASSPATH_MC" bukkit/src bukkit/test
# Signatures (full descriptors): the layer serves the API's, and every older API member that
# changed is adapted or listed as removed.
bash scripts/api-coverage.sh --check "$BUILD/check/bukkit"
fetch_legacy_api
"$JAVA" scripts/ApiSignatures.java "$CLASSPATH_LEGACY_API" "$CLASSPATH_LIBS" "$BUILD/check/bukkit" scripts/api-signatures-baseline.txt
for compat in compat/*/; do
    fetch_compat "$(basename "$compat")"
    STUBS=""
    if [[ -d "$compat/stubs" ]]; then
        compile_java "$BUILD/check/stubs-$(basename "$compat")" "" "$compat/stubs"
        STUBS=":$BUILD/check/stubs-$(basename "$compat")"
    fi
    compile_java "$BUILD/check/compat-$(basename "$compat")" "$BUILD/check/jvm:$BUILD/check/bukkit:$CLASSPATH_LIBS:$CLASSPATH_COMPAT:$CLASSPATH_MC$STUBS" "$compat/src"
done
compile_java "$BUILD/check/examples" "$CLASSPATH_LIBS" examples/hello/src examples/bench/src examples/probe/src examples/behave/src examples/registries/src
compile_java "$BUILD/check/examples-packets" "$CLASSPATH_LIBS:$BUILD/check/compat-protocollib" examples/packets/src
wait "$format_check"
wait "$size_check" || { grep -v '^Starting audit\|^Audit done' "$BUILD/checkstyle.log" >&2; exit 1; }
echo "quick check passed"
