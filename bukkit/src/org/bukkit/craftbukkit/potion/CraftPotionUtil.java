// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.potion;

import org.bukkit.potion.PotionEffect;

/** Compatibility name: Bukkit's potion effects and Mojang's effect instances (NMS mode). */
public final class CraftPotionUtil {
    private CraftPotionUtil() {}

    @SuppressWarnings("unchecked")
    public static net.minecraft.world.effect.MobEffectInstance fromBukkit(PotionEffect effect) {
        return new net.minecraft.world.effect.MobEffectInstance(
                (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>)
                        CraftPotionEffectType.bukkitToMinecraftHolder(effect.getType()),
                effect.getDuration(),
                effect.getAmplifier(),
                effect.isAmbient(),
                effect.hasParticles(),
                effect.hasIcon());
    }

    public static PotionEffect toBukkit(net.minecraft.world.effect.MobEffectInstance effect) {
        return new PotionEffect(
                CraftPotionEffectType.minecraftHolderToBukkit(effect.getEffect()),
                effect.getDuration(),
                effect.getAmplifier(),
                effect.isAmbient(),
                effect.isVisible(),
                effect.showIcon());
    }
}
