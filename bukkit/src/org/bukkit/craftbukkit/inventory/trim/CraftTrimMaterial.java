// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.trim;

import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.inventory.meta.trim.TrimMaterial;

/** Compatibility name: Bukkit's trim materials and Mojang's holders of `trim_material` (NMS mode). */
public final class CraftTrimMaterial {
    private CraftTrimMaterial() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(TrimMaterial value) {
        return CraftVariants.toHolder("trim_material", value);
    }
}
