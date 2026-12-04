// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.registry;

import dev.soulshale.bukkit.Impl;
import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.BlockType;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemType;

import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** A block type with its Vanilla facts, read once from the server ({@code data.block_type}). */
public abstract class VBlockType implements BlockType.Typed<BlockData> {
    private static final MethodHandle NEW = Impl.constructor(VBlockType.class, NamespacedKey.class, MemorySegment.class);

    private final NamespacedKey key;
    private final int defaultState;
    private final int flags;
    private final float hardness;
    private final float blastResistance;
    private final float friction;

    protected VBlockType(NamespacedKey key, MemorySegment info) {
        this.key = key;
        this.defaultState = info.get(JAVA_INT, SsData.BlockTypeInfo.default_state);
        this.flags = info.get(JAVA_INT, SsData.BlockTypeInfo.flags);
        this.hardness = info.get(JAVA_FLOAT, SsData.BlockTypeInfo.hardness);
        this.blastResistance = info.get(JAVA_FLOAT, SsData.BlockTypeInfo.blast_resistance);
        this.friction = info.get(JAVA_FLOAT, SsData.BlockTypeInfo.friction);
    }

    /** The block type {@code key}, null for a block the server does not know. */
    static BlockType create(NamespacedKey key) {
        int kind = dev.soulshale.bukkit.Api.key(key.toString());
        if (kind == SsCore.key.NONE) {
            return null;
        }
        var s = Native.scratch();
        MemorySegment info = s.alloc(SsData.BlockTypeInfo.SIZE);
        info.set(JAVA_INT, SsData.BlockTypeInfo.size, (int) SsData.BlockTypeInfo.SIZE);
        if (SsData.block_type(Native.plugin, kind, info) != SsCore.status.OK) {
            return null;
        }
        try {
            return (VBlockType) NEW.invokeExact(key, info);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    private boolean has(int flag) {
        return (flags & flag) != 0;
    }

    /** Whether the block has a block entity. */
    public boolean hasBlockEntity() {
        return has(SsData.block_type_flag.BLOCK_ENTITY);
    }

    /** The default block state id. */
    public int defaultState() {
        return defaultState;
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }

    @Override
    public Typed<BlockData> typed() {
        return this;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends BlockData> Typed<B> typed(Class<B> blockDataType) {
        return (Typed<B>) this;
    }

    @Override
    public boolean hasItemType() {
        return has(SsData.block_type_flag.ITEM);
    }

    @Override
    public ItemType getItemType() {
        ItemType item = hasItemType() ? Registry.ITEM.get(key) : null;
        if (item == null) {
            throw new IllegalStateException(key + " has no corresponding ItemType");
        }
        return item;
    }

    @Override
    public boolean isSolid() {
        return has(SsData.block_type_flag.SOLID);
    }

    @Override
    public boolean isFlammable() {
        return has(SsData.block_type_flag.FLAMMABLE);
    }

    @Override
    public boolean isBurnable() {
        return has(SsData.block_type_flag.BURNABLE);
    }

    @Override
    public boolean isOccluding() {
        return has(SsData.block_type_flag.OCCLUDING);
    }

    @Override
    public boolean hasGravity() {
        return has(SsData.block_type_flag.GRAVITY);
    }

    @Override
    public float getHardness() {
        return hardness;
    }

    @Override
    public float getBlastResistance() {
        return blastResistance;
    }

    @Override
    public float getSlipperiness() {
        return friction;
    }

    @Override
    public boolean isAir() {
        return has(SsData.block_type_flag.AIR);
    }

    @Override
    public boolean isEnabledByFeature(World world) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public Material asMaterial() {
        return Material.getMaterial(key.getKey().toUpperCase(Locale.ROOT));
    }

    @Override
    public String translationKey() {
        return KeyedStandIn.translationKey("block", key);
    }

    @Override
    public String getTranslationKey() {
        return translationKey();
    }

    @Override
    public String toString() {
        return "BlockType{" + key + "}";
    }

    @Override
    public Class<BlockData> getBlockDataClass() {
        @SuppressWarnings("unchecked")
        Class<BlockData> c = (Class<BlockData>) dev.soulshale.bukkit.VBlockData.dataClass(asMaterial());
        return c;
    }

    @Override
    public BlockData createBlockData() {
        return dev.soulshale.bukkit.VBlockData.of(defaultState);
    }

    @Override
    public BlockData createBlockData(String data) {
        return dev.soulshale.bukkit.VBlockData.parse(data == null || data.isEmpty() ? key.toString()
                : data.startsWith("[") ? key + data : data);
    }
}
