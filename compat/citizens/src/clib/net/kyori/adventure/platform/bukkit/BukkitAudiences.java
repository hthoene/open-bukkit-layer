// SPDX-License-Identifier: GPL-3.0-only
package clib.net.kyori.adventure.platform.bukkit;

import clib.net.kyori.adventure.audience.Audience;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Soulshale's stand-in for Adventure's Bukkit audiences in Citizens (Adventure's own ones start
 * facets that need Minecraft's internals): the audiences are the Bukkit senders themselves, which
 * get Citizens' messages as the server's own Adventure text (the bridge's {@code audiences}).
 * Citizens loads Adventure's Bukkit platform under this relocated name; this type comes first in
 * its class path. Written for the Open Bukkit Layer; no code of Adventure.
 */
public interface BukkitAudiences {
    /** The audiences of {@code plugin}: Citizens asks for them once, when it configures its messages. */
    static BukkitAudiences create(Plugin plugin) {
        return org.openbukkit.compat.citizens.Bridge.audiences(BukkitAudiences.class.getClassLoader());
    }

    Audience sender(CommandSender sender);

    Audience player(Player player);
}
