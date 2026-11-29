// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.Map;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Item meta under the configuration alias {@code ItemMeta}, as on CraftBukkit: plugins read
 * metas back from {@link ItemMeta#serialize()} maps through it (also with CraftBukkit's keys
 * such as {@code display-name} and {@code lore}).
 */
@SerializableAs("ItemMeta")
public final class SerializableMeta implements ConfigurationSerializable {
    private SerializableMeta() {}

    public static ItemMeta deserialize(Map<String, Object> map) {
        if (map == null) {
            throw new IllegalArgumentException("Cannot deserialize null map");
        }
        return dev.vanillite.bukkit.VItemMeta.deserialize(map);
    }

    @Override
    public Map<String, Object> serialize() {
        throw new UnsupportedOperationException("Serialize the item meta itself");
    }
}
