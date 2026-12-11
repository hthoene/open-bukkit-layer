// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Keyed;
import org.openbukkit.NmsMode;

/**
 * Bukkit's registry values and Mojang's holders of the same registry, by key (NMS mode): what the
 * {@code bukkitToMinecraftHolder}/{@code minecraftHolderToBukkit} pairs of CraftBukkit's variant
 * classes do.
 */
public final class CraftVariants {
    private CraftVariants() {}

    /** Mojang's holder of a Bukkit value of the registry {@code registry} (without namespace). */
    public static net.minecraft.core.Holder<?> toHolder(String registry, Keyed value) {
        NmsMode.require("CraftBukkit " + registry + " conversion");
        return (net.minecraft.core.Holder<?>) NmsMode.registryHolder(registry, value.getKey());
    }

    /** The Bukkit value of Mojang's holder. */
    public static <B extends Keyed> B toBukkit(
            RegistryKey<B> key, String registry, net.minecraft.core.Holder<?> holder) {
        NmsMode.require("CraftBukkit " + registry + " conversion");
        org.bukkit.NamespacedKey k = NmsMode.registryKey(registry, holder.value());
        return k == null
                ? null
                : RegistryAccess.registryAccess().getRegistry(key).get(k);
    }
}
