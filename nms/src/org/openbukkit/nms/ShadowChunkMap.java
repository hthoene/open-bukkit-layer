// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * The chunk map of a shadow level: an empty shell without Mojang's chunk system, there only for
 * its entity trackers ({@link ShadowTracking}) and the chunks actually sent to players.
 */
final class ShadowChunkMap extends ChunkMap {
    private ShadowChunkMap() {
        super(null, null, null, null, null, null, null, null, null, null, 0, false);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public boolean isChunkTracked(ServerPlayer player, int chunkX, int chunkZ) {
        ShadowLevel level = (ShadowLevel) Fields.get(this, ChunkMap.class, "level");
        return player.level() == level
                && Nms.host()
                        .readWorld(
                                level.dimensionName(),
                                () -> Nms.host().bukkitEntity(player) instanceof org.bukkit.entity.Player viewer
                                        && viewer.getWorld() == Nms.host().bukkitWorld(level.dimensionName())
                                        && viewer.isChunkSent(org.bukkit.Chunk.getChunkKey(chunkX, chunkZ)));
    }

    /** The players who see a chunk; {@code borderOnly}: only those at whose view's edge it is. */
    @Override
    public java.util.List<ServerPlayer> getPlayers(net.minecraft.world.level.ChunkPos pos, boolean borderOnly) {
        ShadowLevel level = (ShadowLevel) Fields.get(this, ChunkMap.class, "level");
        java.util.List<ServerPlayer> out = new java.util.ArrayList<>();
        for (ServerPlayer player : level.playerList()) {
            if (isChunkTracked(player, pos.x(), pos.z()) && (!borderOnly || onBorder(player, pos.x(), pos.z()))) {
                out.add(player);
            }
        }
        return out;
    }

    private boolean onBorder(ServerPlayer player, int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !isChunkTracked(player, x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * A chunk's data as Mojang reads it from its region file (map renderers such as Dynmap
     * read chunks this way): Soulshale's chunk in memory as it is now, else as last saved, in
     * Vanilla's chunk format whatever format the world is stored in.
     */
    @Override
    public java.util.concurrent.CompletableFuture<java.util.Optional<net.minecraft.nbt.CompoundTag>> read(
            net.minecraft.world.level.ChunkPos pos) {
        ShadowLevel level = (ShadowLevel) Fields.get(this, ChunkMap.class, "level");
        return Nms.host().chunkNbt(level.dimensionName(), pos.x(), pos.z()).thenApply(bytes -> {
            if (bytes == null) {
                return java.util.Optional.empty();
            }
            try {
                net.minecraft.nbt.CompoundTag tag = net.minecraft.nbt.NbtIo.read(
                        new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes)));
                if (tag.getBooleanOr("isLightOn", false)) {
                    // Complete light, marked as Paper marks it (BetterView sends only lit chunks).
                    tag.putInt(
                            LIGHT_VERSION, ca.spottedleaf.moonrise.patches.starlight.util.SaveUtil.getLightVersion());
                }
                return java.util.Optional.of(tag);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    private static final String LIGHT_VERSION = "starlight.light_version";

    /**
     * Mojang's upgrade of chunk data to this version: {@link #read} gives it in this version
     * already. Older data (a plugin's own) goes through the data fixer.
     */
    public net.minecraft.nbt.CompoundTag upgradeChunkTag(net.minecraft.nbt.CompoundTag tag) {
        int version = net.minecraft.nbt.NbtUtils.getDataVersion(tag, -1);
        int current =
                net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version();
        if (version >= current) {
            return tag;
        }
        ShadowLevel level = (ShadowLevel) Fields.get(this, ChunkMap.class, "level");
        net.minecraft.world.level.chunk.storage.SimpleRegionStorage.injectDatafixingContext(
                tag, getChunkDataFixContextTag(level.dimension(), java.util.Optional.empty()));
        net.minecraft.nbt.CompoundTag out = net.minecraft.util.datafix.DataFixTypes.CHUNK.update(
                net.minecraft.util.datafix.DataFixers.getDataFixer(), tag, version, current);
        out.remove("__context");
        net.minecraft.nbt.NbtUtils.addDataVersion(out, current);
        return out;
    }

    /**
     * The chunk holder of a chunk: none, Soulshale keeps no Mojang chunk holders (as Paper's
     * {@code ChunkHolderManager} here); plugins read chunks with {@link #read} then.
     */
    @Override
    public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long key) {
        return null;
    }
}
