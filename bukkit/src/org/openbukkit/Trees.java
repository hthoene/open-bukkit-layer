// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.TreeType;
import org.bukkit.block.BlockState;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * {@code generateTree}: Vanilla's configured tree features of the data packs, placed by the
 * server as a growing sapling places them ({@code SoulWorlds.place_feature}).
 */
final class Trees {
    private Trees() {}

    /** The configured feature a tree type grows. */
    static String feature(TreeType type) {
        return switch (type) {
            case TREE -> "minecraft:oak";
            case BIG_TREE -> "minecraft:fancy_oak";
            case REDWOOD -> "minecraft:spruce";
            case TALL_REDWOOD -> "minecraft:pine";
            case BIRCH -> "minecraft:birch";
            case JUNGLE -> "minecraft:mega_jungle_tree";
            case SMALL_JUNGLE -> "minecraft:jungle_tree_no_vine";
            case COCOA_TREE -> "minecraft:jungle_tree";
            case JUNGLE_BUSH -> "minecraft:jungle_bush";
            case RED_MUSHROOM -> "minecraft:huge_red_mushroom";
            case BROWN_MUSHROOM -> "minecraft:huge_brown_mushroom";
            case SWAMP -> "minecraft:swamp_oak";
            case ACACIA -> "minecraft:acacia";
            case DARK_OAK -> "minecraft:dark_oak";
            case MEGA_REDWOOD -> "minecraft:mega_spruce";
            case MEGA_PINE -> "minecraft:mega_pine";
            case TALL_BIRCH -> "minecraft:super_birch_bees_0002";
            case CHORUS_PLANT -> "minecraft:chorus_plant";
            case CRIMSON_FUNGUS -> "minecraft:crimson_fungus_planted";
            case WARPED_FUNGUS -> "minecraft:warped_fungus_planted";
            case AZALEA -> "minecraft:azalea_tree";
            case MANGROVE -> "minecraft:mangrove";
            case TALL_MANGROVE -> "minecraft:tall_mangrove";
            case CHERRY -> "minecraft:cherry";
            case PALE_OAK -> "minecraft:pale_oak";
            case PALE_OAK_CREAKING -> "minecraft:pale_oak_creaking";
            case RED_POPLAR -> "minecraft:red_poplar";
            case ORANGE_POPLAR -> "minecraft:orange_poplar";
            case YELLOW_POPLAR -> "minecraft:yellow_poplar";
        };
    }

    /** A block the feature set: its position and numeric state. */
    record Placed(int x, int y, int z, int state) {}

    /**
     * Places (or with {@code capture} only plans) the tree of {@code type} at {@code at}: the
     * blocks it set, each once with its state after; empty when it did not grow there. The
     * random is the world's without {@code random}, else seeded from it.
     */
    static List<Placed> place(VWorld world, Location at, java.util.Random random, TreeType type, boolean capture) {
        return plan(world, at, random, type, capture, null, 0, 0, 0);
    }

    static List<Placed> plan(
            VWorld world,
            Location at,
            java.util.Random random,
            TreeType type,
            boolean capture,
            MemorySegment blocks,
            int x,
            int y,
            int z) {
        var s = Native.scratch();
        MemorySegment spec = s.alloc(SoulWorlds.FeatureSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulWorlds.FeatureSpec.size, (int) SoulWorlds.FeatureSpec.SIZE);
        MemorySegment.copy(s.str(feature(type)), 0, spec, SoulWorlds.FeatureSpec.feature, SoulCore.Str.SIZE);
        spec.set(JAVA_INT, SoulWorlds.FeatureSpec.origin + SoulCore.BlockPos.x, at.getBlockX());
        spec.set(JAVA_INT, SoulWorlds.FeatureSpec.origin + SoulCore.BlockPos.y, at.getBlockY());
        spec.set(JAVA_INT, SoulWorlds.FeatureSpec.origin + SoulCore.BlockPos.z, at.getBlockZ());
        int flags = capture ? SoulWorlds.FEATURE_FLAG_CAPTURE : 0;
        if (random != null) {
            flags |= SoulWorlds.FEATURE_FLAG_SEEDED;
            spec.set(JAVA_LONG, SoulWorlds.FeatureSpec.seed, random.nextLong());
        }
        spec.set(JAVA_INT, SoulWorlds.FeatureSpec.flags, flags);
        List<Placed> out = new ArrayList<>();
        int status = Native.forEach(
                sink -> blocks == null
                        ? SoulWorlds.place_feature(Ctx.current(), Api.world(world.id), spec, sink)
                        : SoulWorlds.plan_feature(
                                Native.plugin, spec, s.pos(x, y, z), s.items(blocks, blocks.byteSize() / 4), sink),
                item -> out.add(new Placed(
                        item.get(JAVA_INT, SoulWorlds.FeatureBlock.pos + SoulCore.BlockPos.x),
                        item.get(JAVA_INT, SoulWorlds.FeatureBlock.pos + SoulCore.BlockPos.y),
                        item.get(JAVA_INT, SoulWorlds.FeatureBlock.pos + SoulCore.BlockPos.z),
                        item.get(JAVA_INT, SoulWorlds.FeatureBlock.state))));
        if (status == SoulCore.STATUS_NOT_FOUND) {
            return List.of();
        }
        Ctx.check(status, "World.generateTree");
        return out;
    }

    /** {@code World.generateTree} with a {@code BlockChangeDelegate}: the delegate sets the blocks. */
    static boolean place(VWorld world, Location at, TreeType type, org.bukkit.BlockChangeDelegate delegate) {
        List<Placed> blocks = place(world, at, null, type, true);
        for (Placed p : blocks) {
            if (!delegate.setBlockData(p.x(), p.y(), p.z(), VBlockData.of(p.state()))) return false;
        }
        return !blocks.isEmpty();
    }

    /**
     * {@code RegionAccessor.generateTree} with a consumer or a predicate: each planned block as a
     * state the consumer may change, set unless the predicate refuses it.
     */
    static boolean place(
            VWorld world,
            Location at,
            java.util.Random random,
            TreeType type,
            java.util.function.Consumer<? super BlockState> consumer,
            java.util.function.Predicate<? super BlockState> predicate) {
        List<Placed> blocks = place(world, at, random, type, true);
        for (Placed p : blocks) {
            BlockState state =
                    VBlock.withState(world, p.x(), p.y(), p.z(), p.state()).getState();
            if (consumer != null) {
                consumer.accept(state);
            }
            if (predicate == null || predicate.test(state)) {
                if (!state.update(true, true)) return false;
            }
        }
        return !blocks.isEmpty();
    }
}
