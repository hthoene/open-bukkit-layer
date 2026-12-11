// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.generator;

import java.util.Set;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import org.bukkit.FeatureFlag;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;

/**
 * The {@link WorldInfo} of a world before it exists, from Mojang's dimension type (NMS mode
 * only): what a plugin that creates a world hands its generator for its default biome provider.
 */
public class CraftWorldInfo implements WorldInfo {
    private final String name;
    private final NamespacedKey key;
    private final long seed;
    private final FeatureFlagSet features;
    private final World.Environment environment;
    private final DimensionType type;
    private final UUID uid;

    public CraftWorldInfo(
            String name,
            NamespacedKey key,
            long seed,
            FeatureFlagSet features,
            World.Environment environment,
            DimensionType type,
            ChunkGenerator generator,
            RegistryAccess registries,
            UUID uid) {
        this.name = name;
        this.key = key;
        this.seed = seed;
        this.features = features;
        this.environment = environment;
        this.type = type;
        this.uid = uid;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public UUID getUID() {
        return uid;
    }

    @Override
    public World.Environment getEnvironment() {
        return environment;
    }

    @Override
    public long getSeed() {
        return seed;
    }

    @Override
    public int getMinHeight() {
        return type.minY();
    }

    @Override
    public int getMaxHeight() {
        return type.minY() + type.height();
    }

    /** Vanilla's biome source of the world: it exists once the world does ({@code World.vanillaBiomeProvider()}). */
    @Override
    public BiomeProvider vanillaBiomeProvider() {
        throw new UnsupportedOperationException(
                "Open Bukkit Layer: the vanilla biome provider of " + name + " exists once the world does");
    }

    public Set<FeatureFlag> getFeatureFlags() {
        return io.papermc.paper.world.flag.PaperFeatureFlagProviderImpl.fromNms(features);
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }
}
