// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.registry;

import dev.soulshale.bukkit.Impl;
import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import org.bukkit.inventory.ItemRarity;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.BlockType;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.meta.ItemMeta;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/** An item type with its Vanilla facts, read once from the server ({@code data.item_type}). */
public abstract class VItemType implements ItemType.Typed<ItemMeta> {
    private static final MethodHandle NEW = Impl.constructor(VItemType.class, NamespacedKey.class, MemorySegment.class);

    private final NamespacedKey key;
    private final int maxStack;
    private final int maxDamage;
    private final int blockState;
    private final int flags;
    private final int rarity;

    protected VItemType(NamespacedKey key, MemorySegment info) {
        this.key = key;
        this.maxStack = info.get(JAVA_INT, SsData.ItemTypeInfo.max_stack_size);
        this.maxDamage = info.get(JAVA_INT, SsData.ItemTypeInfo.max_damage);
        this.blockState = info.get(JAVA_INT, SsData.ItemTypeInfo.block_state);
        this.flags = info.get(JAVA_INT, SsData.ItemTypeInfo.flags);
        this.rarity = info.get(JAVA_INT, SsData.ItemTypeInfo.rarity);
    }

    /** The item type {@code key}, null for an item the server does not know. */
    static ItemType create(NamespacedKey key) {
        int kind = dev.soulshale.bukkit.Api.key(key.toString());
        if (kind == SsCore.key.NONE) {
            return null;
        }
        var s = Native.scratch();
        MemorySegment info = s.alloc(SsData.ItemTypeInfo.SIZE);
        info.set(JAVA_INT, SsData.ItemTypeInfo.size, (int) SsData.ItemTypeInfo.SIZE);
        if (SsData.item_type(Native.plugin, kind, info) != SsCore.status.OK) {
            return null;
        }
        try {
            return (VItemType) NEW.invokeExact(key, info);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    public com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            getDefaultAttributeModifiers() {
        return dev.soulshale.bukkit.VItemMeta.defaultModifiers(key, null);
    }

    @Override
    public com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            getDefaultAttributeModifiers(org.bukkit.inventory.EquipmentSlot slot) {
        return dev.soulshale.bukkit.VItemMeta.defaultModifiers(key, slot);
    }

    @Override
    public org.bukkit.inventory.ItemStack createItemStack() {
        return createItemStack(1);
    }

    @Override
    public org.bukkit.inventory.ItemStack createItemStack(int amount) {
        return dev.soulshale.bukkit.VItemStack.of(asMaterial(), amount);
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }

    @Override
    public Typed<ItemMeta> typed() {
        return this;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <M extends ItemMeta> Typed<M> typed(Class<M> metaType) {
        return (Typed<M>) this;
    }

    @Override
    public boolean hasBlockType() {
        return blockState != -1;
    }

    @Override
    public BlockType getBlockType() {
        if (!hasBlockType()) {
            throw new IllegalStateException(key + " has no corresponding BlockType");
        }
        Native.scratch();
        String name = Native.readString(buf -> SsBlocks.state_text(Native.plugin, blockState, buf));
        if (name == null) {
            throw new IllegalStateException(key + " has no corresponding BlockType");
        }
        int props = name.indexOf('[');
        return Registry.BLOCK.get(NamespacedKey.fromString(props < 0 ? name : name.substring(0, props)));
    }

    @Override
    public int getMaxStackSize() {
        return maxStack;
    }

    @Override
    public short getMaxDurability() {
        return (short) maxDamage;
    }

    @Override
    public boolean isEdible() {
        return (flags & SsData.item_type_flag.EDIBLE) != 0;
    }

    @Override
    public boolean isRecord() {
        return (flags & SsData.item_type_flag.RECORD) != 0;
    }

    @Override
    public boolean isCompostable() {
        return (flags & SsData.item_type_flag.COMPOSTABLE) != 0;
    }

    @Override
    public ItemRarity getItemRarity() {
        return switch (rarity) {
            case 1 -> ItemRarity.UNCOMMON;
            case 2 -> ItemRarity.RARE;
            case 3 -> ItemRarity.EPIC;
            default -> ItemRarity.COMMON;
        };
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
        return KeyedStandIn.translationKey(hasBlockType() ? "block" : "item", key);
    }

    @Override
    public String getTranslationKey() {
        return translationKey();
    }

    @Override
    public String toString() {
        return "ItemType{" + key + "}";
    }
}
