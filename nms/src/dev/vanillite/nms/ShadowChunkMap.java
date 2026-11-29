// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * The chunk map of a shadow level: an empty shell without Mojang's chunk system, there only for
 * its entity trackers ({@link ShadowTracking}). Vanillite decides what a player sees, so every
 * chunk counts as tracked by everyone.
 */
final class ShadowChunkMap extends ChunkMap {
    private ShadowChunkMap() {
        super(null, null, null, null, null, null, null, null, null, null, 0, false);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public boolean isChunkTracked(ServerPlayer player, int chunkX, int chunkZ) {
        return true;
    }

    /**
     * A chunk's data as Mojang reads it from its region file (map renderers such as Dynmap
     * read chunks this way): Vanillite's chunk in memory as it is now, else as last saved, in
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
                return java.util.Optional.of(net.minecraft.nbt.NbtIo.read(
                        new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes))));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
