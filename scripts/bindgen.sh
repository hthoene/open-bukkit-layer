#!/usr/bin/env bash
# Regenerates the Java bindings of the plugin ABI (soulshale-jvm/java/src/dev/soulshale/jvm/abi).
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
cargo run --release -q -p soulshale-jvm --bin soulshale-jvm-bindgen -- soulshale-jvm/java/src
