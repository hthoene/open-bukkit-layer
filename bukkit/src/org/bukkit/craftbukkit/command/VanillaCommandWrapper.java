// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.command;

import org.bukkit.command.CommandSender;
import org.openbukkit.NmsMode;

/**
 * Compatibility name for command libraries (cloud, CommandAPI) that map a Bukkit sender to
 * Mojang's command source (NMS mode). Loading the class loads none of Mojang's classes.
 */
public final class VanillaCommandWrapper {
    private VanillaCommandWrapper() {}

    /** Mojang's command source of {@code sender}: a proxied native sender's own, else the sender's. */
    public static net.minecraft.commands.CommandSourceStack getListener(CommandSender sender) {
        NmsMode.require("VanillaCommandWrapper.getListener");
        if (sender instanceof ProxiedNativeCommandSender proxied) {
            return proxied.getHandle();
        }
        return (net.minecraft.commands.CommandSourceStack) NmsMode.commandSource(sender);
    }
}
