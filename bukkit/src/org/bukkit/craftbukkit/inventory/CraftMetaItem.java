// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Compatibility name of item meta, the base of the layer's {@link ItemMeta}: libraries such as
 * NBT-API look this class and its {@code unhandledTags}, {@code displayName} and {@code lore} up
 * by name. Serialized under the alias {@code ItemMeta} ({@link SerializableMeta}).
 */
@org.bukkit.configuration.serialization.DelegateDeserialization(SerializableMeta.class)
public abstract class CraftMetaItem implements ItemMeta {
    /**
     * Paper's registry of persistent data conversions, which plugins read by reflection (eco
     * finds it as the field of {@code CraftMetaArmor}'s superclass).
     */
    static final org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry DATA_TYPE_REGISTRY =
            org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry.SHARED;

    /** The components the layer does not model, by id, as parsed SNBT (they survive a round trip). */
    protected Map<String, Object> unhandledTags = new LinkedHashMap<>();
    /** The custom name; here by this name because GUI libraries (triumph-gui) look the field up. */
    protected Component displayName;
    /** The lore lines; here by this name for the same libraries. */
    protected List<Component> lore;

    protected CraftMetaItem() {}

    @Override
    public abstract CraftMetaItem clone();
}
