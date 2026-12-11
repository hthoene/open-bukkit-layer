#!/usr/bin/env bash
# Regenerates the Java bindings of the plugin ABI (openbukkit-jvm/java/src/org/openbukkit/abi) and
# its C header for hosts in other languages (embedding/include/soulshale.h).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
cargo run --release -q -p openbukkit-jvm --bin openbukkit-jvm-bindgen -- --header embedding/include/soulshale.h openbukkit-jvm/java/src
