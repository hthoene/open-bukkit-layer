// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import java.lang.invoke.MethodHandle;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

/**
 * A block state as Bukkit {@link BlockData}: its state id; text and type come from the server.
 * Each block is an instance of its data class ({@code Ageable} for wheat, {@code Stairs} for
 * stairs, as {@code BlockType.Typed} names it), with the properties of {@link BlockProperties}.
 */
public abstract class VBlockData extends BlockProperties implements BlockData {
    private static final java.util.Map<Material, MethodHandle> TYPED = new java.util.concurrent.ConcurrentHashMap<>();

    protected VBlockData(int state) {
        super(state);
    }

    public static BlockData of(int state) {
        try {
            return (VBlockData) TYPED.computeIfAbsent(Materials.of(state), VBlockData::constructor).invokeExact(state);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    private static MethodHandle constructor(Material material) {
        Class<?> data = dataClass(material);
        Class<? extends VBlockData> base = BlockDataKinds.base(data);
        return data == BlockData.class
                ? Impl.constructor(base, int.class).asType(java.lang.invoke.MethodType.methodType(VBlockData.class, int.class))
                : Impl.constructorWith(base, data, VBlockData.class, int.class);
    }

    /**
     * The block data interface of a block type, as the API declares it ({@code BlockType.Typed<Ageable> WHEAT});
     * {@code BlockData} for blocks without one.
     */
    public static Class<? extends BlockData> dataClass(Material material) {
        if (material == null || !material.isBlock() || material.isLegacy()) {
            return BlockData.class;
        }
        try {
            java.lang.reflect.Type t = org.bukkit.block.BlockType.class.getField(material.getKey().getKey().toUpperCase(
                    java.util.Locale.ROOT)).getGenericType();
            if (t instanceof java.lang.reflect.ParameterizedType p && p.getActualTypeArguments()[0] instanceof Class<?> c
                    && BlockData.class.isAssignableFrom(c)) {
                return c.asSubclass(BlockData.class);
            }
        } catch (NoSuchFieldException e) {
            return BlockData.class;
        }
        return BlockData.class;
    }

    /** The block data of a text such as {@code minecraft:oak_log[axis=x]} (missing properties: defaults). */
    public static BlockData parse(String text) {
        String t = text.strip();
        if (!t.contains(":")) {
            t = "minecraft:" + t;
        }
        int id = NativeAccess.stateId(t);
        if (id < 0 && t.contains("[")) {
            // Fill the properties the text leaves out from the default state.
            String type = t.substring(0, t.indexOf('['));
            int def = NativeAccess.stateId(type);
            String full = def < 0 ? null : NativeAccess.stateName(def);
            if (full != null && full.contains("[")) {
                java.util.Map<String, String> props = props(full);
                props.putAll(props(t));
                StringBuilder b = new StringBuilder(type).append('[');
                props.forEach((k, v) -> b.append(b.charAt(b.length() - 1) == '[' ? "" : ",").append(k).append('=').append(v));
                id = NativeAccess.stateId(b.append(']').toString());
            }
        }
        if (id < 0) {
            throw new IllegalArgumentException("Could not parse data: " + text);
        }
        return of(id);
    }

    private static java.util.Map<String, String> props(String name) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        int open = name.indexOf('[');
        if (open < 0) {
            return out;
        }
        for (String p : name.substring(open + 1, name.length() - 1).split(",")) {
            int eq = p.indexOf('=');
            if (eq > 0) {
                out.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
            }
        }
        return out;
    }

    @Override
    public int stateId() {
        return state;
    }

    @Override
    public Material getMaterial() {
        return Materials.of(state);
    }

    @Override
    public String getAsString() {
        String s = NativeAccess.stateName(state);
        return s == null ? "minecraft:air" : s;
    }

    @Override
    public String getAsString(boolean hideUnspecified) {
        return getAsString();
    }

    /** A detached block state of this data (no world), with an empty block entity where it has one. */
    @Override
    public org.bukkit.block.BlockState createBlockState() {
        return ArgumentValues.blockState(getAsString(), java.util.Map.of());
    }

    /** Vanilla's {@code canOcclude}, a fact of the block. */
    @Override
    public boolean isOccluding() {
        return getMaterial().asBlockType().isOccluding();
    }

    @Override
    public org.bukkit.SoundGroup getSoundGroup() {
        return BlockFacts.of(state).sound();
    }

    @Override
    public org.bukkit.block.PistonMoveReaction getPistonMoveReaction() {
        return BlockFacts.pistonReaction(state);
    }

    @Override
    public int getLightEmission() {
        return BlockFacts.of(state).lightEmission();
    }

    @Override
    public org.bukkit.Color getMapColor() {
        return BlockFacts.mapColor(state);
    }

    @Override
    public boolean isRandomlyTicked() {
        return BlockFacts.of(state).has(dev.soulshale.jvm.abi.SsData.block_state_flag.RANDOM_TICKS);
    }

    @Override
    public boolean requiresCorrectToolForDrops() {
        return BlockFacts.of(state).has(dev.soulshale.jvm.abi.SsData.block_state_flag.REQUIRES_TOOL);
    }

    @Override
    public boolean isPreferredTool(org.bukkit.inventory.ItemStack tool) {
        return BlockFacts.preferredTool(tool, state);
    }

    /** Replaceable when placing a block, a fact of the block type. */
    @Override
    public boolean isReplaceable() {
        int[] info = NativeAccess.blockType(getMaterial().getKey().toString());
        return info != null && (info[3] & dev.soulshale.jvm.abi.SsData.block_type_flag.REPLACEABLE) != 0;
    }

    @Override
    public boolean matches(BlockData data) {
        return data instanceof VBlockData d && d.state == state;
    }

    @Override
    public BlockData merge(BlockData data) {
        return data;
    }

    @Override
    public BlockData clone() {
        return of(state);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VBlockData d && d.state == state;
    }

    @Override
    public int hashCode() {
        return state;
    }

    @Override
    public String toString() {
        return "SoulshaleBlockData{" + getAsString() + "}";
    }
}
