// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import dev.vanillite.bukkit.NmsMode;

/** Compatibility name: Mojang's registries of the shadow server (NMS mode). */
public final class CraftRegistry {
    private CraftRegistry() {}

    public static net.minecraft.core.RegistryAccess getMinecraftRegistry() {
        NmsMode.require("CraftRegistry.getMinecraftRegistry");
        return (net.minecraft.core.RegistryAccess) NmsMode.registries();
    }

    public static <E> net.minecraft.core.Registry<E> getMinecraftRegistry(
            net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<E>> key) {
        return getMinecraftRegistry().lookupOrThrow(key);
    }
}
