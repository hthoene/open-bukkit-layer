// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.bukkit.craftbukkit.generator.CustomChunkGenerator;

/**
 * The biomes of a world whose plugin generator replaced the Mojang chunk generator of its
 * shadow level with its own (NMS mode; Iris does, and its Bukkit biome provider is a stand-in):
 * the generated chunks take their biomes from that generator's biome source, as on Paper, where
 * Mojang's biome step asks it. Only loaded in NMS mode.
 */
final class NmsBiomes {
    private NmsBiomes() {}

    /** A world's plugin generator and the biome resolver of its biome source. */
    record Source(ChunkGenerator generator, BiomeResolver biomes) {
        /** The biome key of a 4×4×4 cell (quart coordinates). */
        String biome(int qx, int qy, int qz) {
            Holder<Biome> biome = biomes.getNoiseBiome(qx, qy, qz);
            return biome.unwrapKey().map(k -> k.identifier().toString()).orElse(null);
        }
    }

    private static final Map<String, Source> SOURCES = new ConcurrentHashMap<>();

    /** The biome source a plugin installed in the world's generator; null while it has the layer's. */
    static Source of(String dimension) {
        ServerChunkCache chunks;
        try {
            chunks = ((ServerLevel) dev.soulshale.nms.Nms.level(dimension)).getChunkSource();
        } catch (IllegalArgumentException e) {
            // not yet known to the plugins: its own provider's biomes
            return null;
        }
        ChunkGenerator generator = chunks.getGenerator();
        if (generator == null || generator.getClass() == CustomChunkGenerator.class
                || !(generator instanceof CustomChunkGenerator)) {
            return null;
        }
        Source known = SOURCES.get(dimension);
        if (known != null && known.generator == generator) {
            return known;
        }
        Source created = new Source(generator, generator.getBiomeSource().createUncachedResolver(chunks.randomState()));
        SOURCES.put(dimension, created);
        return created;
    }
}
