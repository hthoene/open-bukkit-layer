// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Compatibility name of item meta, the base of the layer's {@link ItemMeta}: libraries such as
 * NBT-API look this class and its {@code unhandledTags} up by name.
 */
public abstract class CraftMetaItem implements ItemMeta {
    /** The components the layer does not model, by id, as parsed SNBT (they survive a round trip). */
    protected Map<String, Object> unhandledTags = new LinkedHashMap<>();

    protected CraftMetaItem() {}

    @Override
    public abstract CraftMetaItem clone();
}
