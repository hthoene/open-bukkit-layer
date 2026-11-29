// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.command;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.command.CommandSender;

/**
 * Compatibility name for command frameworks (cloud) that map a Bukkit sender to Mojang's command
 * source by reflection. The return type is {@code Object} (on Paper {@code CommandSourceStack}),
 * so looking the method up loads none of Mojang's classes without NMS mode.
 */
public final class VanillaCommandWrapper {
    private VanillaCommandWrapper() {}

    public static Object getListener(CommandSender sender) {
        NmsMode.require("VanillaCommandWrapper.getListener");
        return NmsMode.commandSource(sender);
    }
}
