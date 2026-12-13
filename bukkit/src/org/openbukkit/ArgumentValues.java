// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.command.brigadier.argument.predicate.BlockInWorldPredicate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * The values behind Paper's {@code blockState}, {@code blockInWorldPredicate} and
 * {@code itemStackPredicate} arguments: detached block states, Vanilla's block predicate test
 * ({@code BlockPredicateArgument}) and component tests of items.
 */
public final class ArgumentValues {
    private ArgumentValues() {}

    /**
     * A detached block state of {@code text} ({@code id[properties]}, missing properties at
     * their defaults) with {@code nbt} as its block entity data; null for an unknown block.
     */
    public static BlockState blockState(String text, Map<String, Object> nbt) {
        BlockData data;
        try {
            data = VBlockData.parse(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return blockState(((VBlockData) data).stateId(), 0, 0, 0, nbt);
    }

    /**
     * A detached block state (no world) of block state {@code state} at {@code x, y, z} with
     * {@code nbt} as its block entity data where the block has one.
     */
    public static BlockState blockState(int state, int x, int y, int z, Map<String, Object> nbt) {
        Material type = Materials.of(state);
        if (type.asBlockType() instanceof org.openbukkit.registry.VBlockType t && t.hasBlockEntity()) {
            Map<String, Object> m = new LinkedHashMap<>(nbt);
            m.put("id", VTileKinds.blockEntityId(type, Map.of()));
            return VTileKinds.of(null, x, y, z, state, m);
        }
        return VBlockState.create(null, x, y, z, state);
    }

    /** Whether a block is known ({@code minecraft:stone}) or a block tag exists ({@code tag}). */
    public static boolean knownBlock(String id, boolean tag) {
        NamespacedKey key = NamespacedKey.fromString(id);
        if (key == null) {
            return false;
        }
        return tag
                ? Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class) != null
                : org.bukkit.Registry.MATERIAL.get(key) instanceof Material m && m.isBlock();
    }

    /**
     * Vanilla's block predicate: the block's type is {@code id} (or in tag {@code id}), its
     * properties have the given values and its block entity data contains {@code nbt} (null:
     * no test); {@code UNLOADED_CHUNK} when the chunk is not loaded and may not be.
     */
    public static BlockInWorldPredicate.Result test(
            Block block,
            boolean load,
            String id,
            boolean tag,
            Map<String, String> properties,
            Map<String, Object> nbt) {
        if (!load && !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            return BlockInWorldPredicate.Result.UNLOADED_CHUNK;
        }
        BlockData data = block.getBlockData();
        Material type = data.getMaterial();
        boolean matches;
        if (tag) {
            NamespacedKey key = NamespacedKey.fromString(id);
            Tag<Material> t = key == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
            matches = t != null && t.isTagged(type);
        } else {
            matches = type.getKey().toString().equals(id);
        }
        if (matches && !properties.isEmpty()) {
            Map<String, String> actual = properties(data.getAsString());
            for (var p : properties.entrySet()) {
                if (!p.getValue().equals(actual.get(p.getKey()))) {
                    matches = false;
                    break;
                }
            }
        }
        if (matches && nbt != null) {
            String read = NativeAccess.blockEntity(block.getWorld(), block.getX(), block.getY(), block.getZ());
            matches = read != null && contains(nbt, Snbt.compound(read));
        }
        return matches ? BlockInWorldPredicate.Result.TRUE : BlockInWorldPredicate.Result.FALSE;
    }

    /** The properties of a block state text such as {@code minecraft:oak_log[axis=x]}. */
    private static Map<String, String> properties(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        int open = text.indexOf('[');
        if (open < 0 || !text.endsWith("]")) {
            return out;
        }
        for (String p : text.substring(open + 1, text.length() - 1).split(",")) {
            int eq = p.indexOf('=');
            if (eq > 0) {
                out.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
            }
        }
        return out;
    }

    /**
     * Vanilla's partial NBT match ({@code NbtUtils.compareNbt} with partial lists): every key
     * of a compound matches, every element of a list is matched by one of the other list.
     */
    public static boolean contains(Object expected, Object actual) {
        if (expected instanceof Map<?, ?> e) {
            if (!(actual instanceof Map<?, ?> a)) {
                return false;
            }
            for (var entry : e.entrySet()) {
                if (!contains(entry.getValue(), a.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (expected instanceof List<?> e) {
            if (!(actual instanceof List<?> a)) {
                return false;
            }
            if (e.isEmpty()) {
                return a.isEmpty();
            }
            for (Object x : e) {
                boolean found = false;
                for (Object y : a) {
                    if (contains(x, y)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        }
        return expected != null && expected.equals(actual);
    }

    /** The effective value of a data component of an item (its own or its type's); null without one. */
    public static Object component(ItemStack item, String component) {
        long stack = Api.stack(VItemStack.snbt(item));
        String value;
        try {
            value = Native.readString(buf -> SoulItems.component(
                    Native.plugin, stack, Native.scratchKept().str(component), buf));
        } finally {
            Api.release(stack);
        }
        return value != null ? Snbt.parse(value) : null;
    }

    /** Whether an item is of type {@code id} or in item tag {@code id}. */
    public static boolean itemIs(ItemStack item, String id, boolean tag) {
        NamespacedKey key = NamespacedKey.fromString(id);
        if (key == null) {
            return false;
        }
        if (tag) {
            Tag<Material> t = Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
            return t != null && t.isTagged(item.getType());
        }
        return item.getType().getKey().equals(key);
    }

    /** Whether an item tag exists ({@code tag}) or an item is known. */
    public static boolean knownItem(String id, boolean tag) {
        NamespacedKey key = NamespacedKey.fromString(id);
        if (key == null) {
            return false;
        }
        return tag
                ? Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class) != null
                : org.bukkit.Registry.MATERIAL.get(key) instanceof Material m && m.isItem();
    }
}
