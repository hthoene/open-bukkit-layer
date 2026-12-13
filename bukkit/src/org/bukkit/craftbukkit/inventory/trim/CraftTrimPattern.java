// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.trim;

import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.inventory.meta.trim.TrimPattern;

/** Compatibility name: Bukkit's trim patterns and Mojang's holders of `trim_pattern` (NMS mode). */
public final class CraftTrimPattern {
    private CraftTrimPattern() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(TrimPattern value) {
        return CraftVariants.toHolder("trim_pattern", value);
    }
}
