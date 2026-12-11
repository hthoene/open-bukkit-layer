// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.world.migration;

import java.io.IOException;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource;

/**
 * Paper's move of a world folder of the old layout (a folder per world beside the main world)
 * into the main world's {@code dimensions} folder. Soulshale reads and writes its worlds'
 * folders itself: plugins cannot move them; the server's world import does.
 */
public final class WorldFolderMigration {
    private WorldFolderMigration() {}

    /** Whether the worlds of the start are loaded: Soulshale loads them before plugins enable. */
    public static boolean didInitialLoad = true;

    public static void migrateStartupWorld(
            LevelStorageSource.LevelStorageAccess access,
            HolderLookup.Provider registries,
            String name,
            ResourceKey<LevelStem> stem,
            ResourceKey<Level> dimension)
            throws IOException {
        throw unsupported(name);
    }

    public static void migrateApiWorld(
            LevelStorageSource.LevelStorageAccess access,
            HolderLookup.Provider registries,
            String name,
            ResourceKey<LevelStem> stem,
            ResourceKey<Level> dimension)
            throws IOException {
        throw unsupported(name);
    }

    /** Waits for the migration of the start's worlds: there is none to wait for. */
    public static synchronized void warnAndDelayStartupMigration() {}

    private static IOException unsupported(String name) {
        return new IOException("Open Bukkit Layer: plugins cannot move the world folder " + name
                + "; load the world through the server (extra-worlds) or its world import");
    }
}
