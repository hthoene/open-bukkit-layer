// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsData;

/**
 * What the server is ({@code data.game}, data 1.8): the Minecraft version, data and protocol version, and the
 * server software's name and version. Read once; a server without it, or a value it leaves empty, gets
 * Soulshale's.
 */
record ServerGame(String minecraft, int dataVersion, int protocol, String brand, String version) {
    private static final ServerGame SOULSHALE = new ServerGame("26.3", 5023, 777, "Soulshale", "");

    /** The server's answer, read on first use. */
    static ServerGame get() {
        return Holder.GAME;
    }

    private static final class Holder {
        static final ServerGame GAME = read();
    }

    private static ServerGame read() {
        ServerGame[] found = {null};
        try {
            Native.scratch();
            int status = Native.forEach(sink -> SsData.game(Native.plugin, sink), item -> found[0] = new ServerGame(
                    Native.string(item.asSlice(SsData.GameInfo.minecraft, SsCore.Str.SIZE)),
                    item.get(JAVA_INT, SsData.GameInfo.data_version),
                    item.get(JAVA_INT, SsData.GameInfo.protocol),
                    Native.string(item.asSlice(SsData.GameInfo.brand, SsCore.Str.SIZE)),
                    Native.string(item.asSlice(SsData.GameInfo.version, SsCore.Str.SIZE))));
            if (status != SsCore.status.OK || found[0] == null) {
                return SOULSHALE;
            }
        } catch (UnsupportedOperationException e) {
            // A server before data 1.8, or no server (the self test).
            return SOULSHALE;
        }
        ServerGame g = found[0];
        return new ServerGame(
                g.minecraft.isEmpty() ? SOULSHALE.minecraft : g.minecraft,
                g.dataVersion > 0 ? g.dataVersion : SOULSHALE.dataVersion,
                g.protocol > 0 ? g.protocol : SOULSHALE.protocol,
                g.brand.isEmpty() ? SOULSHALE.brand : g.brand,
                g.version);
    }
}
