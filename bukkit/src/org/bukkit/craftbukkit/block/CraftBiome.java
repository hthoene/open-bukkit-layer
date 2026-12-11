// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.Registry;
import org.bukkit.block.Biome;
import org.openbukkit.NmsMode;

/** Compatibility name: Bukkit's biomes and Mojang's, by registry key (NMS mode). */
public final class CraftBiome {
    private CraftBiome() {}

    public static net.minecraft.world.level.biome.Biome bukkitToMinecraft(Biome biome) {
        NmsMode.require("CraftBiome.bukkitToMinecraft");
        return (net.minecraft.world.level.biome.Biome) NmsMode.registryValue("worldgen/biome", biome.getKey());
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> bukkitToMinecraftHolder(
            Biome biome) {
        NmsMode.require("CraftBiome.bukkitToMinecraftHolder");
        return (net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>)
                NmsMode.registryHolder("worldgen/biome", biome.getKey());
    }

    public static Biome minecraftToBukkit(net.minecraft.world.level.biome.Biome biome) {
        NmsMode.require("CraftBiome.minecraftToBukkit");
        return Registry.BIOME.get(NmsMode.registryKey("worldgen/biome", biome));
    }

    public static Biome minecraftHolderToBukkit(
            net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return minecraftToBukkit(biome.value());
    }
}
