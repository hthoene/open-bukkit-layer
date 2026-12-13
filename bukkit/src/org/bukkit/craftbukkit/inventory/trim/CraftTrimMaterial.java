// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.trim;

import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.openbukkit.registry.VDataEntry;

/**
 * Compatibility name of the trim materials of the server's registry: every {@link TrimMaterial}
 * the layer hands out is one (plugins cast to it), and its statics convert to Mojang's holders of
 * {@code trim_material} (NMS mode).
 */
public abstract class CraftTrimMaterial extends VDataEntry implements TrimMaterial {
    protected CraftTrimMaterial(NamespacedKey key, String registry) {
        super(key, registry);
    }

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(TrimMaterial value) {
        return CraftVariants.toHolder("trim_material", value);
    }

    /** Mojang's trim material of this entry (NMS mode); typed {@code Object} as Paper's erased handle. */
    public Object getHandle() {
        return bukkitToMinecraftHolder(this).value();
    }
}
