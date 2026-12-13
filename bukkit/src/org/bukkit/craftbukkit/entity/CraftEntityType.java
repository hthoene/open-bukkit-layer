// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import org.bukkit.Registry;
import org.bukkit.entity.EntityType;
import org.openbukkit.NmsMode;

/** Compatibility name: Bukkit's entity types and Mojang's, by registry key (NMS mode). */
public final class CraftEntityType {
    private CraftEntityType() {}

    public static net.minecraft.world.entity.EntityType<?> bukkitToMinecraft(EntityType type) {
        NmsMode.require("CraftEntityType.bukkitToMinecraft");
        return (net.minecraft.world.entity.EntityType<?>) NmsMode.registryValue("entity_type", type.getKey());
    }

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(EntityType type) {
        return org.bukkit.craftbukkit.CraftVariants.toHolder("entity_type", type);
    }

    public static EntityType minecraftToBukkit(net.minecraft.world.entity.EntityType<?> type) {
        NmsMode.require("CraftEntityType.minecraftToBukkit");
        return Registry.ENTITY_TYPE.get(NmsMode.registryKey("entity_type", type));
    }
}
