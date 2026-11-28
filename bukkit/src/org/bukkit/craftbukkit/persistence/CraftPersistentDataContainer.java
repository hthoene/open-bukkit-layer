// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.persistence;

import dev.vanillite.bukkit.NmsMode;
import java.util.AbstractMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * Compatibility name of persistent data containers, the base of the layer's: in NMS mode its
 * values as Mojang's NBT ({@link #toTagCompound}, {@link #getRaw}, {@link #putAll}), as NBT-API and
 * WorldEdit adapters use them.
 */
public abstract class CraftPersistentDataContainer implements PersistentDataContainer {
    protected CraftPersistentDataContainer() {}

    /** This container's values as an SNBT compound. */
    protected abstract String nbtText();

    /** Adds the values of an SNBT compound, replacing values with the same key. */
    protected abstract void putNbtText(String snbt);

    /** Removes the value of a key ({@code namespace:key}). */
    protected abstract void removeRaw(String key);

    /** Removes every value. */
    protected abstract void clearRaw();

    public net.minecraft.nbt.CompoundTag toTagCompound() {
        NmsMode.require("CraftPersistentDataContainer.toTagCompound");
        return (net.minecraft.nbt.CompoundTag) NmsMode.tag(nbtText());
    }

    public void putAll(net.minecraft.nbt.CompoundTag tag) {
        NmsMode.require("CraftPersistentDataContainer.putAll");
        putNbtText(NmsMode.snbt(tag));
    }

    public void putAll(Map<String, net.minecraft.nbt.Tag> values) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        values.forEach(tag::put);
        putAll(tag);
    }

    /** The values as Mojang's tags by key; changes through the map change this container. */
    public Map<String, net.minecraft.nbt.Tag> getRaw() {
        NmsMode.require("CraftPersistentDataContainer.getRaw");
        return new AbstractMap<>() {
            @Override
            public Set<Map.Entry<String, net.minecraft.nbt.Tag>> entrySet() {
                return toTagCompound().entrySet();
            }

            @Override
            public net.minecraft.nbt.Tag get(Object key) {
                return key instanceof String k ? toTagCompound().get(k) : null;
            }

            @Override
            public net.minecraft.nbt.Tag put(String key, net.minecraft.nbt.Tag value) {
                net.minecraft.nbt.Tag old = get(key);
                net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
                tag.put(key, value);
                CraftPersistentDataContainer.this.putAll(tag);
                return old;
            }

            @Override
            public net.minecraft.nbt.Tag remove(Object key) {
                net.minecraft.nbt.Tag old = get(key);
                if (key instanceof String k) {
                    removeRaw(k);
                }
                return old;
            }

            @Override
            public void clear() {
                clearRaw();
            }
        };
    }
}
