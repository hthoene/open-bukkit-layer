#!/usr/bin/env bash
# Measures the share of the Paper API that the layer implements (scripts/ApiCoverage.java):
# compiles the layer and writes build/api-coverage/coverage.md (per package) and methods.tsv
# (every counted method with its status: implemented, throws, missing).
# --check <classes dir>: only fails when a layer method serves an API method with another return
# type (the quick check; the classes are compiled already).
# Usage: scripts/api-coverage.sh [--no-compile | --check <classes dir> | --calls <scan dir>]
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
if [[ "${1:-}" != --calls || -z "${CLASSPATH_LIBS:-}" ]]; then
    fetch_libraries
fi
CLASSES="$BUILD/coverage/bukkit"
OUT="$BUILD/api-coverage"
CHECK=()
if [[ "${1:-}" == --check ]]; then
    CLASSES="$2"
    OUT="$BUILD/check/api-coverage"
    CHECK=(--check)
elif [[ "${1:-}" == --calls ]]; then
    CLASSES="$BUILD/classes/bukkit"
    OUT="$2"
    CHECK=(--calls "$OUT")
elif [[ "${1:-}" != --no-compile ]]; then
    fetch_minecraft
    compile_java "$BUILD/coverage/jvm" "" openbukkit-jvm/java/src
    compile_java "$BUILD/coverage/nms" "$CLASSPATH_LIBS:$CLASSPATH_MC" nms/src
    compile_java "$BUILD/coverage/bukkit" "$BUILD/coverage/jvm:$BUILD/coverage/nms:$CLASSPATH_LIBS:$CLASSPATH_MC" bukkit/src
fi
PAPER_API="$(tr ':' '\n' <<<"$CLASSPATH_LIBS" | grep '/paper-api-')"
# Family bases: the layer makes their subclasses for every subinterface at run time (Impl.of).
"$JAVA" -cp "$CLASSPATH_LIBS" scripts/ApiCoverage.java "$PAPER_API" "$CLASSES" "$OUT" "${CHECK[@]}" \
    org.openbukkit.VEntity=org.bukkit.entity.Entity \
    org.openbukkit.VItemMeta=org.bukkit.inventory.meta.ItemMeta \
    org.openbukkit.VBlockData=org.bukkit.block.data.BlockData \
    org.openbukkit.VTileState=org.bukkit.block.TileState \
    org.openbukkit.VContainerState=org.bukkit.block.Container \
    org.openbukkit.VMenuInventory=org.bukkit.inventory.Inventory \
    'org.openbukkit.BlockDataKinds$ChestKind=org.bukkit.block.data.type.Chest' \
    'org.openbukkit.BlockDataKinds$SlabKind=org.bukkit.block.data.type.Slab' \
    'org.openbukkit.BlockDataKinds$PistonKind=org.bukkit.block.data.type.TechnicalPiston' \
    'org.openbukkit.BlockDataKinds$RailKind=org.bukkit.block.data.Rail' \
    'org.openbukkit.BlockDataKinds$StairsKind=org.bukkit.block.data.type.Stairs' \
    'org.openbukkit.BlockDataKinds$ComparatorKind=org.bukkit.block.data.type.Comparator' \
    'org.openbukkit.BlockDataKinds$StructureKind=org.bukkit.block.data.type.StructureBlock' \
    'org.openbukkit.BlockDataKinds$TestBlockKind=org.bukkit.block.data.type.TestBlock' \
    'org.openbukkit.BlockDataKinds$MultipleFacingKind=org.bukkit.block.data.MultipleFacing'
