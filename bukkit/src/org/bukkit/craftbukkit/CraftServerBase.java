// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import dev.soulshale.bukkit.NmsMode;
import dev.soulshale.bukkit.VServer;

/**
 * The superclass of the server object, whose generated class is named
 * {@code org.bukkit.craftbukkit.CraftServer}, as on Paper: plugins find the server
 * implementation's package (unversioned, as on current Paper) through that name and cast to it.
 * In NMS mode {@link #getServer()} is the shadow {@code MinecraftServer}.
 */
public abstract class CraftServerBase extends VServer {
    protected CraftServerBase() {}

    /** Mirrored: plugins look it up as a method of CraftServer itself (SCore, Take It Out). */
    @dev.soulshale.bukkit.Impl.Mirrored
    public net.minecraft.server.dedicated.DedicatedServer getServer() {
        NmsMode.require("CraftServer.getServer");
        return (net.minecraft.server.dedicated.DedicatedServer) NmsMode.server();
    }

    @dev.soulshale.bukkit.Impl.Mirrored
    public net.minecraft.server.dedicated.DedicatedPlayerList getHandle() {
        return getServer().getPlayerList();
    }
}
