// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import org.openbukkit.NmsMode;
import org.openbukkit.VServer;

/**
 * The superclass of the server object, whose generated class is named
 * {@code org.bukkit.craftbukkit.CraftServer}, as on Paper: plugins find the server
 * implementation's package (unversioned, as on current Paper) through that name and cast to it.
 * In NMS mode {@link #getServer()} is the shadow {@code MinecraftServer}.
 */
public abstract class CraftServerBase extends VServer {
    protected CraftServerBase() {}

    /** How often the server was reloaded ({@code /reload}); plugins read it to tell a reload from a start. */
    public int reloadCount;

    @Override
    public void reload() {
        reloadCount++;
        super.reload();
    }

    /** Mirrored: plugins look it up as a method of CraftServer itself (SCore, Take It Out). */
    @org.openbukkit.Impl.Mirrored
    public net.minecraft.server.dedicated.DedicatedServer getServer() {
        NmsMode.require("CraftServer.getServer");
        return (net.minecraft.server.dedicated.DedicatedServer) NmsMode.server();
    }

    @org.openbukkit.Impl.Mirrored
    public net.minecraft.server.dedicated.DedicatedPlayerList getHandle() {
        return getServer().getPlayerList();
    }

    /** The chunk generator bukkit.yml names for a world ({@code worlds.<name>.generator}); null when none. */
    public org.bukkit.generator.ChunkGenerator getGenerator(String world) {
        return namedChunkGenerator(world);
    }

    /** The biome provider of the generator bukkit.yml names for a world; null when none. */
    public org.bukkit.generator.BiomeProvider getBiomeProvider(String world) {
        return namedBiomeProvider(world);
    }
}
