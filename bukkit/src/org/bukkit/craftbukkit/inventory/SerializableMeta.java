// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.Map;
import org.bukkit.inventory.meta.ItemMeta;

/** Compatibility name of CraftBukkit's item meta deserialization; not supported yet. */
public final class SerializableMeta {
    private SerializableMeta() {}

    public static ItemMeta deserialize(Map<String, Object> map) {
        throw new IllegalArgumentException("Vanillite: deserializing item meta is not supported yet");
    }
}
