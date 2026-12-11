#!/usr/bin/env bash
# Builds the release archive of the layer for a target:
# build/release/openbukkit-<version>-<target>.tar.gz with the directory openbukkit/ (the
# Soulshale plugin package). Soulshale's plugins.openbukkit.auto-setup downloads it from the GitHub
# release and unpacks it into plugins/.
# Usage: scripts/package.sh [<target> [<library>]]
#   <target>   Rust target triple of the archive (default: this machine's)
#   <library>  the layer library built for <target> (openbukkit_jvm.dll, libopenbukkit_jvm.dylib,
#              libopenbukkit_jvm.so) in place of this machine's; the Java parts are the same on
#              every target, so the release builds them once and only the library per target.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"

VERSION="$(sed -n 's/^version = "\(.*\)"/\1/p' package/plugin.toml)"
TARGET="${1:-$(rustc -vV | sed -n 's/^host: //p')}"
LIBRARY="${2:-}"
if [[ -z "$LIBRARY" || ! -f "$BUILD/dist/plugins/openbukkit/plugin.toml" ]]; then
    "$ROOT/scripts/build.sh"
fi
OUT="$BUILD/release"
STAGE="$OUT/stage-$TARGET"
rm -rf "$STAGE"
mkdir -p "$STAGE"
cp -r "$BUILD/dist/plugins/openbukkit" "$STAGE/"
if [[ -n "$LIBRARY" ]]; then
    rm -f "$STAGE"/openbukkit/{libopenbukkit_jvm.so,libopenbukkit_jvm.dylib,openbukkit_jvm.dll}
    cp "$LIBRARY" "$STAGE/openbukkit/"
fi
cp LICENSE NOTICE "$STAGE/openbukkit/"
NAME="openbukkit-$VERSION-$TARGET.tar.gz"
tar --sort=name --owner=0 --group=0 --numeric-owner --mtime='@0' \
    -C "$STAGE" -czf "$OUT/$NAME" openbukkit
rm -rf "$STAGE"
echo "packaged $OUT/$NAME"
