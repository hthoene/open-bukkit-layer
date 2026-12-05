// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.io;

import net.minecraft.server.level.ServerLevel;

/** Paper's region file IO; Soulshale writes its chunks itself. */
public final class MoonriseRegionFileIO {
    private MoonriseRegionFileIO() {}

    /** Writes the pending chunk data of {@code level}: the server's own saving does that. */
    public static void flush(ServerLevel level) {}
}
