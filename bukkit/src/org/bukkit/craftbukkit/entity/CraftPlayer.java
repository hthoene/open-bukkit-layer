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

    public com.mojang.authlib.GameProfile getProfile() {
        return getHandle().getGameProfile();
    }
}
