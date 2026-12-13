// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.generator.structure;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.generator.structure.StructureType;

/** Compatibility name: Bukkit's structure types and Mojang's of `worldgen/structure_type` (NMS mode). */
public final class CraftStructureType {
    private CraftStructureType() {}

    public static StructureType minecraftToBukkit(net.minecraft.world.level.levelgen.structure.StructureType<?> type) {
        return CraftVariants.toBukkit(
                RegistryKey.STRUCTURE_TYPE, "worldgen/structure_type", net.minecraft.core.Holder.direct(type));
    }

    public static net.minecraft.world.level.levelgen.structure.StructureType<?> bukkitToMinecraft(StructureType type) {
        return (net.minecraft.world.level.levelgen.structure.StructureType<?>)
                CraftVariants.toHolder("worldgen/structure_type", type).value();
    }
}
