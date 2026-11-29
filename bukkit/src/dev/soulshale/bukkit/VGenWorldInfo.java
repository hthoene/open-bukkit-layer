// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.generator.WorldInfo;

/** The {@link WorldInfo} a Bukkit generator gets: the world it generates, without a world object. */
public abstract class VGenWorldInfo implements WorldInfo {
    private static final MethodHandle NEW = Impl.constructor(VGenWorldInfo.class, String.class, String.class,
            long.class, int.class, int.class);

    private final String name;
    private final String key;
    private final long seed;
    private final int minY;
    private final int height;

    protected VGenWorldInfo(String name, String key, long seed, int minY, int height) {
        this.name = name;
        this.key = key;
        this.seed = seed;
        this.minY = minY;
        this.height = height;
    }

    static VGenWorldInfo create(String name, String key, long seed, int minY, int height) {
        try {
            return (VGenWorldInfo) NEW.invokeExact(name, key, seed, minY, height);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    public String getName() {
        return name;
    }

    /** The UUID {@link VWorld} gives the same dimension. */
    @Override
    public UUID getUID() {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public World.Environment getEnvironment() {
        return switch (key) {
            case "minecraft:the_nether" -> World.Environment.NETHER;
            case "minecraft:the_end" -> World.Environment.THE_END;
            default -> World.Environment.NORMAL;
        };
    }

    @Override
    public long getSeed() {
        return seed;
    }

    @Override
    public int getMinHeight() {
        return minY;
    }

    @Override
    public int getMaxHeight() {
        return minY + height;
    }

    @Override
    public NamespacedKey getKey() {
        return NamespacedKey.fromString(key);
    }
}
