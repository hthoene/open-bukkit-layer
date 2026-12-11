// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import ca.spottedleaf.moonrise.common.time.TickData;
import com.mojang.serialization.Lifecycle;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;

/**
 * What the shadow server reports about its world and its ticks: {@code getWorldData()} (the
 * data packs and feature flags Soulshale loaded; Worlds reads the enabled features),
 * {@code storageSource} (the main world's folder, {@code getWorldPath}; Voxy), the tick rate
 * manager and Paper's tick time statistics ({@code tickTimes*}; TabTPS). It opens no files and
 * locks no world folder.
 */
final class ShadowServerData {
    private ShadowServerData() {}

    /** Paper's tick time intervals: the field name's suffix and its length. */
    private static final String[] INTERVALS = {"5s", "15s", "1m"};

    private static final long[] INTERVAL_NANOS = {5_000_000_000L, 15_000_000_000L, 60_000_000_000L};

    static void install(MinecraftServer server, List<String> packs, FeatureFlagSet features) {
        Path dir = Nms.host().levelDirectory();
        String name = dir == null || dir.getFileName() == null
                ? "world"
                : dir.getFileName().toString();
        LevelSettings settings = new LevelSettings(
                name,
                GameType.SURVIVAL,
                LevelSettings.DifficultySettings.DEFAULT,
                false,
                new WorldDataConfiguration(new DataPackConfig(packs, List.of()), features));
        Fields.set(
                server,
                MinecraftServer.class,
                "worldData",
                new PrimaryLevelData(settings, PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable()));
        if (dir != null) {
            Fields.set(
                    server,
                    MinecraftServer.class,
                    "storageSource",
                    storage(dir.toAbsolutePath().normalize(), name));
        }
        Fields.set(server, MinecraftServer.class, "tickRateManager", new ServerTickRateManager(server));
        for (int i = 0; i < INTERVALS.length; i++) {
            Fields.set(server, MinecraftServer.class, "tickTimes" + INTERVALS[i], new TickData(INTERVAL_NANOS[i]));
        }
    }

    /** The main world's {@code LevelStorageAccess}, without its session lock (Soulshale owns the folder). */
    private static LevelStorageSource.LevelStorageAccess storage(Path dir, String name) {
        LevelStorageSource source = Fields.allocate(LevelStorageSource.class);
        Path base = dir.getParent() == null ? dir : dir.getParent();
        Fields.set(source, LevelStorageSource.class, "baseDir", base);
        Fields.set(source, LevelStorageSource.class, "backupDir", base);
        LevelStorageSource.LevelStorageAccess access = Fields.allocate(LevelStorageSource.LevelStorageAccess.class);
        Class<?> type = LevelStorageSource.LevelStorageAccess.class;
        Fields.set(access, type, "this$0", source);
        Fields.set(access, type, "levelDirectory", new LevelStorageSource.LevelDirectory(dir));
        Fields.set(access, type, "levelId", name);
        Fields.set(access, type, "resources", new ConcurrentHashMap<>());
        return access;
    }
}
