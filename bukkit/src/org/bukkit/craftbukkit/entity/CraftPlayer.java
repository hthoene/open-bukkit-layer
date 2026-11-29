// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.vanillite.bukkit.NmsMode;
import dev.vanillite.bukkit.VWorld;
import java.util.UUID;

/**
 * Compatibility name of players: {@link #getHandle()} is the player's {@code ServerPlayer}
 * mirror, whose {@code connection.send(packet)} sends to the player through Mojang's own
 * encoder (NMS mode).
 */
public abstract class CraftPlayer extends CraftHumanEntity {
    protected CraftPlayer(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.server.level.ServerPlayer getHandle() {
        NmsMode.require("CraftPlayer.getHandle");
        return (net.minecraft.server.level.ServerPlayer) NmsMode.handle(this);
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

    /**
     * Paper writes its own keys ({@code bukkit}, {@code Paper}) into a player's saved data here.
     * Vanillite keeps the keys of a data file that Mojang's classes do not write, so there is
     * nothing to add; plugins that extend this (InvSee++) call it as the super method.
     */
    public void setExtraData(net.minecraft.world.level.storage.ValueOutput output) {}

    public com.mojang.authlib.GameProfile getProfile() {
        return getHandle().getGameProfile();
    }
}
