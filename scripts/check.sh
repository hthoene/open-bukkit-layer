#!/usr/bin/env bash
# Full check: build everything, Rust tests, the layer's self test (generates every API
# implementation class and reads the example plugins, without a server) and the example hosts in
# other languages (scripts/embedding.sh).
# The steps run in parallel as far as they need each other (scripts/env.sh: step). The build's
# steps (scripts/build.sh) are steps of the check, so the test classes compile as soon as the
# layer's classes are built, while the compat modules and examples still build. The compiled
# classes are kept in the cache under a hash of everything the compiler reads and reused while it
# is the same (compile_java with OPENBUKKIT_CLASS_CACHE).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
export OPENBUKKIT_CLASS_CACHE="$CACHE/classes"
mkdir -p "$OPENBUKKIT_CLASS_CACHE"
# Classes nobody used for a day.
find "$OPENBUKKIT_CLASS_CACHE" -mindepth 1 -maxdepth 1 -mmin +1440 -exec rm -rf {} + 2>/dev/null || true
source "$ROOT/scripts/build.sh"
LOGS="$BUILD/logs/check"

step dist "$BUILD_STEPS" package_dist
step rust-tests "" cargo test --workspace
step test-classes "jvm nms bukkit" compile_java "$BUILD/classes/test" \
    "$BUILD/classes/jvm:$BUILD/classes/bukkit:$CLASSPATH_LIBS:$BUILD/classes/nms:$CLASSPATH_MC" bukkit/test
# Without Mojang's classes on the class path: the layer must not need them without NMS mode. The
# legacy material test reads Mojang's jars in a loader of its own (the second argument).
step self-test "test-classes dist" "$JAVA" --enable-native-access=ALL-UNNAMED \
    --add-opens=java.base/java.lang=ALL-UNNAMED -Dopenbukkit.abi.checks=true \
    -cp "$BUILD/classes/test:$BUILD/classes/jvm:$BUILD/classes/bukkit:$CLASSPATH_LIBS" \
    org.openbukkit.SelfTest "$BUILD/dist/plugins" "$CLASSPATH_MC"
# Hosts in other languages: bindings generated from the C header, every example host runs.
step embedding "" "$ROOT/scripts/embedding.sh"
run_steps
report_steps check
echo "check passed"
