// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block.banner;

import org.bukkit.block.banner.PatternType;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: Bukkit's banner pattern types and Mojang's holders of `banner_pattern` (NMS mode). */
public final class CraftPatternType {
    private CraftPatternType() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(PatternType value) {
        return CraftVariants.toHolder("banner_pattern", value);
    }
}
