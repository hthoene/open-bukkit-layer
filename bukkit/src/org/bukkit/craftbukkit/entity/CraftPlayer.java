// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/**
 * Compatibility name of players. {@code getHandle()}, {@code setExtraData} and
 * {@code getProfile()} (NMS mode) are in {@link CraftPlayerHandle}.
 */
@org.bukkit.configuration.serialization.DelegateDeserialization(org.bukkit.craftbukkit.CraftOfflinePlayer.class)
public abstract class CraftPlayer extends CraftPlayerHandle implements org.bukkit.entity.Player {
    protected CraftPlayer(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    /** Every player's own {@code Spigot} part ({@code Player.Spigot}, not an entity's). */
    @Override
    public abstract org.bukkit.entity.Player.Spigot spigot();

    /** At most this many plugin channels per player, as on Paper ({@link #addChannel}). */
    public static final int MAX_CHANNELS = 128;

    /** The plugin channels the client listens on, as far as the server knows ({@link #addChannel}). */
    protected final java.util.Set<String> channels = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Marks a channel as one the client listens on and fires {@code PlayerRegisterChannelEvent}
     * when it is new (CraftBukkit does this for {@code minecraft:register}).
     *
     * @return whether the channel was new
     * @throws IllegalStateException when the player has {@link #MAX_CHANNELS} channels already
     * @throws IllegalArgumentException when the name is no valid channel
     */
    public boolean addChannel(String channel) {
        if (channels.size() >= MAX_CHANNELS) {
            throw new IllegalStateException("Cannot register channel '" + channel + "'. Too many channels registered!");
        }
        String c = org.bukkit.plugin.messaging.StandardMessenger.validateAndCorrectChannel(channel);
        if (!channels.add(c)) {
            return false;
        }
        org.bukkit.Bukkit.getPluginManager()
                .callEvent(new org.bukkit.event.player.PlayerRegisterChannelEvent((org.bukkit.entity.Player) this, c));
        return true;
    }

    /**
     * Paper's: the player's own client sees the player anew (a respawn at the same place, then
     * its state); skin plugins look for this method to know they can change profiles at run time.
     */
    public void refreshPlayer() {
        ((org.openbukkit.VPlayer) this).refresh(true);
    }

    /** The live set of plugin channels the client listens on ({@link #addChannel}). */
    public java.util.Set<String> channels() {
        return channels;
    }

    /** The health in the player's health scale ({@code setHealthScale}), or the plain health when it is not scaled. */
    public float getScaledHealth() {
        org.bukkit.entity.Player p = (org.bukkit.entity.Player) this;
        if (!p.isHealthScaled()) {
            return (float) p.getHealth();
        }
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return (float) (p.getHealth() * p.getHealthScale() / (max == null ? 20.0 : max.getValue()));
    }

    /**
     * The opposite of {@link #addChannel}; fires {@code PlayerUnregisterChannelEvent} when the channel was known.
     *
     * @return whether the channel was known
     */
    public boolean removeChannel(String channel) {
        String c = org.bukkit.plugin.messaging.StandardMessenger.validateAndCorrectChannel(channel);
        if (!channels.remove(c)) {
            return false;
        }
        org.bukkit.Bukkit.getPluginManager()
                .callEvent(
                        new org.bukkit.event.player.PlayerUnregisterChannelEvent((org.bukkit.entity.Player) this, c));
        return true;
    }
}
