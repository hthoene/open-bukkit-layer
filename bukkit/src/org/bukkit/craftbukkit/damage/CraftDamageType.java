// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.damage;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.damage.DamageType;

/** Compatibility name: Bukkit's damage types and Mojang's (NMS mode, ProtocolLib). */
public final class CraftDamageType {
    private CraftDamageType() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(DamageType type) {
        return CraftVariants.toHolder("damage_type", type);
    }

    public static DamageType minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.DAMAGE_TYPE, "damage_type", holder);
    }
}
