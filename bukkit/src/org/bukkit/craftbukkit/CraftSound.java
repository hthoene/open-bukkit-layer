// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Sound;
import org.openbukkit.NmsMode;

/** Compatibility name: Bukkit's sounds and Mojang's sound events (NMS mode). */
public final class CraftSound {
    private CraftSound() {}

    public static net.minecraft.sounds.SoundEvent bukkitToMinecraft(Sound sound) {
        NmsMode.require("CraftSound.bukkitToMinecraft");
        return (net.minecraft.sounds.SoundEvent) bukkitToMinecraftHolder(sound).value();
    }

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(Sound sound) {
        return CraftVariants.toHolder("sound_event", sound);
    }

    public static Sound minecraftToBukkit(net.minecraft.sounds.SoundEvent sound) {
        return minecraftHolderToBukkit(net.minecraft.core.Holder.direct(sound));
    }

    public static Sound minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.SOUND_EVENT, "sound_event", holder);
    }
}
