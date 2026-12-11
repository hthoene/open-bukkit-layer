#!/usr/bin/env bash
# Regenerates the Java bindings of the plugin ABI (openbukkit-jvm/java/src/org/openbukkit/abi).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
cargo run --release -q -p openbukkit-jvm --bin openbukkit-jvm-bindgen -- openbukkit-jvm/java/src
