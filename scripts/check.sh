#!/usr/bin/env bash
# Full check: build everything, Rust tests, and the layer's self test (generates every API
# implementation class and reads the example plugins, without a server).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
"$ROOT/scripts/build.sh"
cargo test --workspace
fetch_libraries
fetch_minecraft
compile_java "$BUILD/classes/test" "$BUILD/classes/jvm:$BUILD/classes/bukkit:$CLASSPATH_LIBS:$BUILD/classes/nms:$CLASSPATH_MC" bukkit/test
# Without Mojang's classes on the class path: the layer must not need them without NMS mode. The
# legacy material test reads Mojang's jars in a loader of its own (the second argument).
"$JAVA" --enable-native-access=ALL-UNNAMED -Dsoulshale.abi.checks=true \
    -cp "$BUILD/classes/test:$BUILD/classes/jvm:$BUILD/classes/bukkit:$CLASSPATH_LIBS" \
    dev.soulshale.bukkit.SelfTest "$BUILD/dist/plugins" "$CLASSPATH_MC"
echo "check passed"
