#!/usr/bin/env bash
# Regenerates the Java bindings of the plugin ABI (openbukkit-jvm/java/src/org/openbukkit/abi), its
# C header for hosts in other languages (embedding/include/soulshale.h) and the host conformance
# plugin (embedding/conformance/).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
cargo run --release -q -p openbukkit-jvm --bin openbukkit-jvm-bindgen -- --header embedding/include/soulshale.h --conformance embedding/conformance openbukkit-jvm/java/src
