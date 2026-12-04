// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * Compatibility name of players. {@code getHandle()}, {@code setExtraData} and
 * {@code getProfile()} (NMS mode) are in {@link CraftPlayerHandle}.
 */
public abstract class CraftPlayer extends CraftPlayerHandle {
    protected CraftPlayer(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    /** The plugin channels the client listens on, as far as the server knows ({@link #addChannel}). */
    protected final java.util.Set<String> channels = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Marks a channel as one the client listens on (CraftBukkit does this for {@code minecraft:register}). */
    public void addChannel(String channel) {
        channels.add(channel);
    }

    public void removeChannel(String channel) {
        channels.remove(channel);
    }
}
