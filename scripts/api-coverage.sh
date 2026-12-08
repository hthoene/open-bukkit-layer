#!/usr/bin/env bash
# Measures the share of the Paper API that the layer implements (scripts/ApiCoverage.java):
# compiles the layer and writes build/api-coverage/coverage.md (per package) and methods.tsv
# (every counted method with its status: implemented, throws, missing).
# --check <classes dir>: only fails when a layer method serves an API method with another return
# type (the quick check; the classes are compiled already).
# Usage: scripts/api-coverage.sh [--no-compile | --check <classes dir>]
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
fetch_libraries
CLASSES="$BUILD/coverage/bukkit"
OUT="$BUILD/api-coverage"
CHECK=""
if [[ "${1:-}" == --check ]]; then
    CLASSES="$2"
    OUT="$BUILD/check/api-coverage"
    CHECK=--check
elif [[ "${1:-}" != --no-compile ]]; then
    fetch_minecraft
    compile_java "$BUILD/coverage/jvm" "" soulshale-jvm/java/src
    compile_java "$BUILD/coverage/nms" "$CLASSPATH_LIBS:$CLASSPATH_MC" nms/src
    compile_java "$BUILD/coverage/bukkit" "$BUILD/coverage/jvm:$BUILD/coverage/nms:$CLASSPATH_LIBS:$CLASSPATH_MC" bukkit/src
fi
PAPER_API="$(tr ':' '\n' <<<"$CLASSPATH_LIBS" | grep '/paper-api-')"
# Family bases: the layer makes their subclasses for every subinterface at run time (Impl.of).
"$JAVA" scripts/ApiCoverage.java "$PAPER_API" "$CLASSES" "$OUT" $CHECK \
    dev.soulshale.bukkit.VEntity=org.bukkit.entity.Entity \
    dev.soulshale.bukkit.VItemMeta=org.bukkit.inventory.meta.ItemMeta \
    dev.soulshale.bukkit.VBlockData=org.bukkit.block.data.BlockData \
    dev.soulshale.bukkit.VTileState=org.bukkit.block.TileState \
    dev.soulshale.bukkit.VContainerState=org.bukkit.block.Container \
    dev.soulshale.bukkit.VMenuInventory=org.bukkit.inventory.Inventory \
    'dev.soulshale.bukkit.BlockDataKinds$ChestKind=org.bukkit.block.data.type.Chest' \
    'dev.soulshale.bukkit.BlockDataKinds$SlabKind=org.bukkit.block.data.type.Slab' \
    'dev.soulshale.bukkit.BlockDataKinds$PistonKind=org.bukkit.block.data.type.TechnicalPiston' \
    'dev.soulshale.bukkit.BlockDataKinds$RailKind=org.bukkit.block.data.Rail' \
    'dev.soulshale.bukkit.BlockDataKinds$StairsKind=org.bukkit.block.data.type.Stairs' \
    'dev.soulshale.bukkit.BlockDataKinds$ComparatorKind=org.bukkit.block.data.type.Comparator' \
    'dev.soulshale.bukkit.BlockDataKinds$StructureKind=org.bukkit.block.data.type.StructureBlock' \
    'dev.soulshale.bukkit.BlockDataKinds$TestBlockKind=org.bukkit.block.data.type.TestBlock' \
    'dev.soulshale.bukkit.BlockDataKinds$MultipleFacingKind=org.bukkit.block.data.MultipleFacing'
