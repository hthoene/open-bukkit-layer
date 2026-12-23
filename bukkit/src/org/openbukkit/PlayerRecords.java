// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulPlayers;
import org.openbukkit.jvm.Native;

/**
 * A player's statistics and obtained advancement criteria as they were when its session ended:
 * what Paper's player object still answers then. Taken only while a plugin could ask for them
 * ({@link #scan}), and read from the server's text with the first question.
 */
final class PlayerRecords {
    /** The method names behind the common start {@code get}. */
    private static final byte[] STATISTIC = "getStatistic".getBytes(StandardCharsets.US_ASCII);

    private static final byte[] PROGRESS = "getAdvancementProgress".getBytes(StandardCharsets.US_ASCII);

    /** The first buffer for the server's text: enough for most players, so it is written once. */
    private static final long BUFFER = 32 * 1024;

    /** Whether a plugin reads statistics or advancements. */
    private static volatile boolean wanted;

    /** The server's text; null once it is read. */
    private String text;

    private final Map<String, Integer> statistics = new HashMap<>();
    /** The obtained criteria of each advancement, with when they were obtained (epoch milliseconds). */
    private final Map<String, Map<String, Long>> advancements = new HashMap<>();

    PlayerRecords(String text) {
        this.text = text;
    }

    /** Looks whether a plugin's class file names one of the methods. */
    static void scan(byte[] bytes) {
        if (wanted) {
            return;
        }
        for (int i = 0, end = bytes.length - STATISTIC.length; i <= end; i++) {
            if (bytes[i] == 'g'
                    && bytes[i + 1] == 'e'
                    && bytes[i + 2] == 't'
                    && (at(bytes, i, STATISTIC) || at(bytes, i, PROGRESS))) {
                wanted = true;
                return;
            }
        }
    }

    private static boolean at(byte[] bytes, int at, byte[] name) {
        return at + name.length <= bytes.length
                && java.util.Arrays.equals(bytes, at, at + name.length, name, 0, name.length);
    }

    /** A plugin asks, perhaps from a class the layer did not load. */
    static void asked() {
        if (!wanted) {
            wanted = true;
        }
    }

    /** The player's records now; null while no plugin could ask, and from a server without them (players before 1.26). */
    static PlayerRecords take(UUID player) {
        if (!wanted || SoulPlayers.hostMinor() < 26) {
            return null;
        }
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(BUFFER);
        int status = SoulPlayers.records(Ctx.current(), s.uuid(player), buf);
        if (status == SoulCore.STATUS_BUFFER_TOO_SMALL) {
            buf = s.strBuf(buf.get(java.lang.foreign.ValueLayout.JAVA_LONG, SoulCore.StrBuf.len));
            status = SoulPlayers.records(Ctx.current(), s.uuid(player), buf);
        }
        return status == SoulCore.STATUS_OK ? new PlayerRecords(Native.string(buf, true)) : null;
    }

    private void read() {
        if (text == null) {
            return;
        }
        JsonObject all = JsonParser.parseString(text).getAsJsonObject();
        for (var e : all.getAsJsonObject("stats").entrySet()) {
            statistics.put(e.getKey(), e.getValue().getAsInt());
        }
        for (var e : all.getAsJsonObject("advancements").entrySet()) {
            Map<String, Long> obtained = new HashMap<>();
            for (Map.Entry<String, JsonElement> c :
                    e.getValue().getAsJsonObject().entrySet()) {
                obtained.put(c.getKey(), c.getValue().getAsLong());
            }
            advancements.put(e.getKey(), obtained);
        }
        text = null;
    }

    /** A statistic by its criteria name ({@link VStatistics}). */
    synchronized int statistic(String criteria) {
        read();
        return statistics.getOrDefault(criteria, 0);
    }

    synchronized void statistic(String criteria, int value) {
        read();
        statistics.put(criteria, value);
    }

    /** When the player obtained a criterion (epoch milliseconds); null for one it lacks. */
    synchronized Long criterion(String advancement, String criterion) {
        read();
        Map<String, Long> obtained = advancements.get(advancement);
        return obtained == null ? null : obtained.get(criterion);
    }

    /** Grants or revokes ({@code at} null) a criterion. */
    synchronized void criterion(String advancement, String criterion, Long at) {
        read();
        Map<String, Long> obtained = advancements.computeIfAbsent(advancement, a -> new HashMap<>());
        if (at == null) {
            obtained.remove(criterion);
        } else {
            obtained.put(criterion, at);
        }
    }
}
