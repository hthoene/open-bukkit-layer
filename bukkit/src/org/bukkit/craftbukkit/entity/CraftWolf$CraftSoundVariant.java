// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Wolf.SoundVariant and Mojang's holders of `wolf_sound_variant` ({@code CraftWolf.CraftSoundVariant} to
 * plugins; a top-level class, so that the name {@code CraftWolf} stays free for the generated entity class in NMS mode). */
public final class CraftWolf$CraftSoundVariant {
    private CraftWolf$CraftSoundVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Wolf.SoundVariant value) {
        return CraftVariants.toHolder("wolf_sound_variant", value);
    }

    public static org.bukkit.entity.Wolf.SoundVariant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.WOLF_SOUND_VARIANT, "wolf_sound_variant", holder);
    }
}
