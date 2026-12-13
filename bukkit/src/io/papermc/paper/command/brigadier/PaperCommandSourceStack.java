// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.command.brigadier;

import com.destroystokyo.paper.brigadier.BukkitBrigadierCommandSource;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;

/**
 * Paper's command source that is Mojang's at the same time: the source of a Paper plugin's
 * Brigadier command in NMS mode is one, and plugins cast to it for {@link #getHandle()}.
 */
public interface PaperCommandSourceStack extends CommandSourceStack, BukkitBrigadierCommandSource {
    /** Mojang's command source. */
    net.minecraft.commands.CommandSourceStack getHandle();

    @Override
    default Entity getBukkitEntity() {
        return getExecutor();
    }

    @Override
    default World getBukkitWorld() {
        Location at = getLocation();
        return at == null ? null : at.getWorld();
    }

    @Override
    default Location getBukkitLocation() {
        return getLocation();
    }

    @Override
    default CommandSender getBukkitSender() {
        return getSender();
    }
}
