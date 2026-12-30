// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulPlayers;
import org.openbukkit.jvm.Native;

/** The saved data of a player as uncompressed NBT with a named root, in the current format. */
final class SavedPlayer {
    private SavedPlayer() {}

    /**
     * The player's data; null when it has none. Of one that just left and that the server still saves,
     * it is what it is saved with ({@link OfflineStats#leaving}): a plugin may keep what it reads and
     * save it later, which must not bring back an older state.
     */
    static byte[] read(UUID player) {
        VPlayerProps.Left left = OfflineStats.leaving(player);
        if (left != null && left.nbt() != null) {
            Map<String, Object> data = left.saved();
            byte[] before = stored(player);
            if (before != null) {
                Map<String, Object> last = BinaryNbt.read(before);
                for (String key : SERVER_KEYS) {
                    if (last.get(key) instanceof Object value) data.putIfAbsent(key, value);
                }
            }
            return BinaryNbt.write(data);
        }
        return stored(player);
    }

    /** Its name and when it was here: the server writes them with a save, the live player has none. */
    private static final List<String> SERVER_KEYS = List.of("bukkit", "Paper");

    private static byte[] stored(UUID player) {
        var s = Native.scratch();
        return Ctx.found(SoulPlayers.saved_data(Native.plugin, s.uuid(player), Native.sink(s)), "saved player data")
                ? Native.sunkBytes()
                : null;
    }

    /**
     * Replaces the top-level keys of an offline player's data by those of {@code nbt}; false when the
     * server refuses it, as the player is online, joins or is still being saved.
     */
    static boolean merge(UUID player, byte[] nbt) {
        var s = Native.scratch();
        MemorySegment data = s.alloc(Math.max(nbt.length, 1));
        MemorySegment.copy(nbt, 0, data, JAVA_BYTE, 0, nbt.length);
        MemorySegment bytes = s.alloc(SoulCore.Bytes.SIZE);
        bytes.set(ADDRESS, SoulCore.Bytes.ptr, data);
        bytes.set(JAVA_LONG, SoulCore.Bytes.len, nbt.length);
        int status = SoulPlayers.save_data(Native.plugin, s.uuid(player), bytes);
        if (status == SoulCore.STATUS_WRONG_PHASE) {
            return false;
        }
        Ctx.check(status, "save_data");
        return true;
    }
}
