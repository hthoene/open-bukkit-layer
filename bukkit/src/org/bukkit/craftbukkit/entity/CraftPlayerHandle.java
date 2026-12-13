// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.NmsMode;
import org.openbukkit.VWorld;

/**
 * {@link CraftPlayer}'s members that name Mojang's types, declared here so that plugins can
 * reflect over CraftPlayer's own members without NMS mode (Multiverse-Inventories looks for
 * {@code getHandle} and goes on without it; see {@link CraftEntityHandle}).
 */
public abstract class CraftPlayerHandle extends CraftHumanEntity {
    CraftPlayerHandle(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    /** The player's {@code ServerPlayer} mirror, whose {@code connection.send(packet)} sends through Mojang's encoder. */
    @Override
    public net.minecraft.server.level.ServerPlayer getHandle() {
        NmsMode.require("CraftPlayer.getHandle");
        return (net.minecraft.server.level.ServerPlayer) NmsMode.handle(this);
    }

    /**
     * Paper writes its own keys ({@code bukkit}, {@code Paper}) into a player's saved data here.
     * Soulshale keeps the keys of a data file that Mojang's classes do not write, so there is
     * nothing to add; plugins that extend CraftPlayer (InvSee++) call it as the super method.
     */
    public void setExtraData(net.minecraft.world.level.storage.ValueOutput output) {}

    /** Paper reads its own keys of a player's saved data here; Soulshale keeps them itself (see {@link #setExtraData}). */
    public void readExtraData(net.minecraft.world.level.storage.ValueInput input) {}

    public com.mojang.authlib.GameProfile getProfile() {
        return getHandle().getGameProfile();
    }
}
