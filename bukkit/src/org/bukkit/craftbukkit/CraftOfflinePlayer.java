// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.serialization.SerializableAs;

/**
 * Compatibility name of offline players (Floodgate looks the class up when it starts). Players
 * and offline players are serialized under the alias {@code Player} and read back as the
 * server's offline player of that UUID (or, in old data, of that name).
 */
@SerializableAs("Player")
public abstract class CraftOfflinePlayer implements OfflinePlayer {
    protected CraftOfflinePlayer() {}

    @SuppressWarnings("deprecation")
    public static OfflinePlayer deserialize(Map<String, Object> args) {
        if (args.get("UUID") instanceof String id) {
            return Bukkit.getServer().getOfflinePlayer(UUID.fromString(id));
        }
        if (args.get("name") instanceof String name) {
            return Bukkit.getServer().getOfflinePlayer(name);
        }
        throw new IllegalArgumentException("An offline player needs a UUID or a name");
    }
}
