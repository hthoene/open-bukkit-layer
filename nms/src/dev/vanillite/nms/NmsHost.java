// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import java.util.List;
import java.util.UUID;

/**
 * What the shadow server needs from the layer that hosts it: Vanillite's state (read when a
 * mirror is refreshed) and the hand-over points for effects. Implemented by the API layer on
 * the plugin ABI; this module itself knows neither the ABI nor the Bukkit API.
 */
public interface NmsHost {
    /** Log levels of {@link #log}. */
    int INFO = 0, WARN = 1, ERROR = 2;

    void log(int level, String message);

    /** Whether the calling thread may touch the worlds (the layer's server thread). */
    boolean isServerThread();

    /** Reserves {@code count} consecutive network entity ids; the first. */
    int reserveEntityIds(int count);

    /** Sends a play packet body (id and fields) to a player. */
    void sendPacket(UUID player, byte[] body);

    /**
     * Sends a play packet body to a player; {@code skipListeners}: past the server's packet
     * listeners (it passed the plugins' Netty handlers already).
     */
    default void sendPacket(UUID player, byte[] body, boolean skipListeners) {
        sendPacket(player, body);
    }

    /**
     * Starts or stops passing every packet of every connection to {@link Taps#packet} (while a
     * plugin taps the network); false when the server cannot.
     */
    default boolean packetTap(boolean on) {
        return false;
    }

    /** Disconnects a player with a reason (JSON text). */
    void kick(UUID player, String reasonJson);

    /** A world of Vanillite: its dimension key and its type in the {@code dimension_type} registry. */
    record World(String dimension, String type) {}

    List<World> worlds();

    /** What a player mirror shows of a player. */
    record Player(UUID uuid, String name, int entityId, String dimension, double x, double y, double z, float yaw,
            float pitch, int gameMode, int ping, String skinValue, String skinSignature) {}

    /** An online player; null when offline. */
    Player player(UUID uuid);

    List<UUID> onlinePlayers();

    /** A block state id at a position; {@code -1} when the chunk is not loaded. */
    int blockState(String dimension, int x, int y, int z);

    /** Sets a block state id at a position (queued for the world's owner). */
    void setBlockState(String dimension, int x, int y, int z, int state);

    /** The world's game time and day time. */
    long[] time(String dimension);

    /** The world's difficulty (0 peaceful to 3 hard). */
    int difficulty(String dimension);

    /** A player's operator level (0 for none, 4 for an operator). */
    int opLevel(UUID player);

    /** The server's tick count. */
    int tickCount();

    /** The player limit. */
    int maxPlayers();

    /** The entries of a registry in protocol id order (Vanillite's view; for the consistency check). */
    List<String> registryEntries(String registry);

    /** The text of a block state id ({@code minecraft:oak_log[axis=y]}); null for an unknown id. */
    String blockStateName(int id);

    /**
     * The players Vanillite shows an entity of a world to (its tracker's viewers); empty from
     * another thread than the world's.
     */
    java.util.List<java.util.UUID> viewers(String dimension, java.util.UUID entity);

    /** The sea level of a world by dimension ({@code ServerLevel.getSeaLevel}, which mobs read when created). */
    int seaLevel(String dimension);

    /** What an entity mirror shows of a (non-player) entity. */
    record Entity(UUID uuid, String type, int entityId, String dimension, double x, double y, double z, float yaw,
            float pitch) {}

    /** The Bukkit object for a mirror ({@code CraftEntity}), null for an entity Vanillite does not have. */
    Object bukkitEntity(Object entity);

    /** The {@code CraftWorld} of a dimension. */
    Object bukkitWorld(String dimension);

    /** The {@code CraftServer}. */
    Object bukkitServer();

    /**
     * NMS mode let go of much heap (Mojang's data fixer after its last use): a moment for the
     * layer's collection while nobody is online.
     */
    default void heapReleased() {}
}
