#!/usr/bin/env bash
# Builds the layer. Output in build/dist/plugins/: bukkit/ (the Soulshale plugin package:
# plugin.toml, the library (libsoulshale_jvm.so/.dylib, soulshale_jvm.dll), soulshale-jvm.jar, soulshale-bukkit.jar, nms.jar) and the example
# plugins HelloBukkit.jar and VBench.jar. Copy the contents into a server's plugins/ directory.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"

cargo build --release --locked -p soulshale-jvm
cargo run --release --locked -q -p soulshale-jvm --bin soulshale-jvm-bindgen -- --check soulshale-jvm/java/src
fetch_libraries
fetch_minecraft

compile_java "$BUILD/classes/jvm" "" soulshale-jvm/java/src
compile_java "$BUILD/classes/nms" "$CLASSPATH_LIBS:$CLASSPATH_MC" nms/src
compile_java "$BUILD/classes/bukkit" "$BUILD/classes/jvm:$BUILD/classes/nms:$CLASSPATH_LIBS:$CLASSPATH_MC" bukkit/src
"$JAVA" scripts/StripBridges.java "$BUILD/classes/bukkit"
cp -r bukkit/resources/. "$BUILD/classes/bukkit/"
# The layer version for the server version string (VBuildInfo).
sed -n 's/^version = "\(.*\)"/\1/p' package/plugin.toml > "$BUILD/classes/bukkit/dev/soulshale/bukkit/layer-version"
for compat in compat/*/; do
    name="$(basename "$compat")"
    fetch_compat "$name"
    STUBS=""
    if [[ -d "$compat/stubs" ]]; then
        # Compile-time stand-ins of types the plugin makes at run time (never in the jar).
        compile_java "$BUILD/stubs/$name" "" "$compat/stubs"
        STUBS=":$BUILD/stubs/$name"
    fi
    compile_java "$BUILD/classes/compat/$name" "$BUILD/classes/jvm:$BUILD/classes/bukkit:$CLASSPATH_LIBS:$CLASSPATH_COMPAT:$CLASSPATH_MC$STUBS" "$compat/src"
    for bundle in $BUNDLE_COMPAT; do
        (cd "$BUILD/classes/compat/$name" && "$JAR" --extract --file "$bundle" && rm -f META-INF/MANIFEST.MF)
    done
    if [[ -d "$compat/resources" ]]; then
        cp -r "$compat/resources/." "$BUILD/classes/compat/$name/"
    fi
done
compile_java "$BUILD/classes/hello" "$CLASSPATH_LIBS" examples/hello/src
cp -r examples/hello/resources/. "$BUILD/classes/hello/"
compile_java "$BUILD/classes/bench" "$CLASSPATH_LIBS" examples/bench/src
cp -r examples/bench/resources/. "$BUILD/classes/bench/"

DIST="$BUILD/dist/plugins"
rm -rf "$BUILD/dist"
mkdir -p "$DIST/bukkit"
cp package/plugin.toml "$DIST/bukkit/"
case "$(uname -s)" in
    Darwin) LIBRARY=libsoulshale_jvm.dylib ;;
    MINGW* | MSYS* | CYGWIN*) LIBRARY=soulshale_jvm.dll ;;
    *) LIBRARY=libsoulshale_jvm.so ;;
esac
cp "target/release/$LIBRARY" "$DIST/bukkit/"
"$JAR" --create --file "$DIST/bukkit/soulshale-jvm.jar" -C "$BUILD/classes/jvm" .
"$JAR" --create --file "$DIST/bukkit/soulshale-bukkit.jar" -C "$BUILD/classes/bukkit" .
"$JAR" --create --file "$DIST/bukkit/nms.jar" -C "$BUILD/classes/nms" .
mkdir -p "$DIST/bukkit/compat"
for compat in "$BUILD"/classes/compat/*/; do
    "$JAR" --create --file "$DIST/bukkit/compat/soulshale-compat-$(basename "$compat").jar" -C "$compat" .
done
"$JAR" --create --file "$DIST/HelloBukkit.jar" -C "$BUILD/classes/hello" .
"$JAR" --create --file "$DIST/VBench.jar" -C "$BUILD/classes/bench" .
echo "built $DIST"
