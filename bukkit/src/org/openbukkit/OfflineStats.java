// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulPlayers;
import org.openbukkit.abi.SoulSlots;
import org.openbukkit.jvm.Native;

/**
 * The statistics of players who are not online. The server reads and replaces the record (players
 * 1.39), so what still waits to be saved counts and the record is found where the server keeps it. An
 * older server has only the file {@code players/stats/<uuid>.json} (Vanilla's {@code
 * ServerStatsCounter}).
 */
final class OfflineStats {
    private OfflineStats() {}

    /** How often a change that meets a joining or leaving player is tried again, once a tick. */
    private static final int TRIES = 100;

    /** One change at a time: each replaces the whole record it read. */
    private static final Object CHANGE = new Object();

    /** A statistic, 0 for one the record does not name or a record nobody can read, as on Paper. */
    static int get(UUID player, String criteria) {
        JsonObject root;
        try {
            root = read(player);
        } catch (IOException | JsonParseException e) {
            Native.log(SoulCore.LOG_LEVEL_WARN, "Could not read the statistics of " + player + ": " + e.getMessage());
            return 0;
        }
        return root == null ? 0 : value(root, criteria);
    }

    /**
     * Changes a statistic. While the player joins or leaves, the server refuses it, as the player's live
     * state is saved over it: then it is made as soon as that is over, on the player if it is online.
     */
    static void change(UUID player, String criteria, IntUnaryOperator change) {
        if (!changed(player, criteria, change)) {
            later(player, criteria, change, TRIES);
        }
    }

    private static void later(UUID player, String criteria, IntUnaryOperator change, int tries) {
        Layer.server.scheduler.onMain(() -> {
            try {
                if (Layer.server.players.get(player) instanceof VPlayer online) {
                    online.changeStatistic(criteria, change);
                } else if (!changed(player, criteria, change)) {
                    if (tries <= 0) throw new IllegalStateException("the server did not take it");
                    later(player, criteria, change, tries - 1);
                }
            } catch (RuntimeException e) {
                Native.log(
                        SoulCore.LOG_LEVEL_WARN,
                        "Could not change the statistic " + criteria + " of " + player + ": " + e.getMessage());
            }
        });
    }

    /** Whether the change is made; false while the server has the player. */
    static boolean changed(UUID player, String criteria, IntUnaryOperator change) {
        synchronized (CHANGE) {
            // Before the record is read: a player that leaves is saved until the server lets go of it, and
            // a record read earlier would undo that save.
            if (served() && listed(player)) {
                return false;
            }
            JsonObject root;
            try {
                root = read(player);
            } catch (IOException | JsonParseException e) {
                throw new IllegalStateException(
                        "Could not read the statistics of " + player + ": " + e.getMessage(), e);
            }
            root = with(root, criteria, change.applyAsInt(root == null ? 0 : value(root, criteria)));
            return write(player, root.toString());
        }
    }

    private static boolean served() {
        return SoulPlayers.hostMinor() >= 39;
    }

    /** Whether the server lists the player as online. */
    private static boolean listed(UUID player) {
        var s = Native.scratch();
        MemorySegment info = s.alloc(SoulPlayers.PlayerInfo.SIZE);
        info.set(
                java.lang.foreign.ValueLayout.JAVA_INT, SoulPlayers.PlayerInfo.size, (int) SoulPlayers.PlayerInfo.SIZE);
        return SoulPlayers.info(Native.plugin, s.uuid(player), info) == SoulCore.STATUS_OK;
    }

    /** The record; null when the player has none. */
    private static JsonObject read(UUID player) throws IOException {
        String text;
        if (served()) {
            var s = Native.scratch();
            int status = SoulPlayers.saved_record(
                    Native.plugin, s.uuid(player), SoulSlots.PLAYER_RECORD_STATS, Native.sink(s));
            if (status == SoulCore.STATUS_NOT_FOUND) return null;
            if (status != SoulCore.STATUS_OK) throw new IOException("the server cannot read them (" + status + ")");
            text = new String(Native.sunkBytes(), StandardCharsets.UTF_8);
        } else {
            Path file = file(player);
            if (!Files.exists(file)) return null;
            text = Files.readString(file);
        }
        if (JsonParser.parseString(text) instanceof JsonObject root) return root;
        throw new JsonParseException("no JSON object");
    }

    /** Replaces the record; false while the server refuses it for a player that joins or leaves. */
    private static boolean write(UUID player, String text) {
        if (!served()) {
            Path file = file(player);
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, text);
                return true;
            } catch (IOException e) {
                throw new IllegalStateException(
                        "Could not write the statistics of " + player + ": " + e.getMessage(), e);
            }
        }
        var s = Native.scratch();
        int status = SoulPlayers.replace_record(
                Native.plugin,
                s.uuid(player),
                SoulSlots.PLAYER_RECORD_STATS,
                EntityApi.bytes(s, text.getBytes(StandardCharsets.UTF_8)));
        if (status == SoulCore.STATUS_WRONG_PHASE) return false;
        Ctx.check(status, "OfflinePlayer.setStatistic");
        return true;
    }

    private static Path file(UUID player) {
        return Layer.server
                .getLevelDirectory()
                .resolve("players")
                .resolve("stats")
                .resolve(player + ".json");
    }

    /** {@code minecraft.custom:minecraft.jump} as the record's type and key ({@code minecraft:custom}, {@code minecraft:jump}). */
    private static String[] key(String criteria) {
        int colon = criteria.indexOf(':');
        return new String[] {
            criteria.substring(0, colon).replaceFirst("\\.", ":"),
            criteria.substring(colon + 1).replaceFirst("\\.", ":")
        };
    }

    static int value(JsonObject root, String criteria) {
        String[] k = key(criteria);
        return root.get("stats") instanceof JsonObject stats
                        && stats.get(k[0]) instanceof JsonObject type
                        && type.get(k[1]) instanceof JsonPrimitive v
                        && v.isNumber()
                ? v.getAsInt()
                : 0;
    }

    /**
     * The record with a statistic set, everything else as it was. Refuses one from before Minecraft
     * 1.13, whose statistics have other names: the server upgrades it when the player joins.
     */
    static JsonObject with(JsonObject record, String criteria, int value) {
        JsonObject root = record == null ? new JsonObject() : record;
        if (!root.isEmpty() && !(root.get("stats") instanceof JsonObject)) {
            throw new IllegalStateException("The statistics are of an old Minecraft version");
        }
        if (!root.has("DataVersion")) {
            root.addProperty("DataVersion", org.bukkit.Bukkit.getUnsafe().getDataVersion());
        }
        String[] k = key(criteria);
        child(child(root, "stats"), k[0]).addProperty(k[1], value);
        return root;
    }

    private static JsonObject child(JsonObject parent, String key) {
        if (parent.get(key) instanceof JsonObject o) {
            return o;
        }
        JsonObject o = new JsonObject();
        parent.add(key, o);
        return o;
    }
}
