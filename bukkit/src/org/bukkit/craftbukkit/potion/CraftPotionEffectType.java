// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.potion;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.potion.PotionEffectType;

/** Compatibility name: Bukkit's potion effect types and Mojang's mob effects (NMS mode, ProtocolLib). */
public final class CraftPotionEffectType {
    private CraftPotionEffectType() {}

    public static net.minecraft.world.effect.MobEffect bukkitToMinecraft(PotionEffectType type) {
        return (net.minecraft.world.effect.MobEffect)
                bukkitToMinecraftHolder(type).value();
    }

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(PotionEffectType type) {
        return CraftVariants.toHolder("mob_effect", type);
    }

    public static PotionEffectType minecraftToBukkit(net.minecraft.world.effect.MobEffect effect) {
        return minecraftHolderToBukkit(net.minecraft.core.Holder.direct(effect));
    }

    public static PotionEffectType minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.MOB_EFFECT, "mob_effect", holder);
    }
}
