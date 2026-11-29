// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.fawe;

import com.fastasyncworldedit.core.extent.processor.lighting.Relighter;
import java.util.concurrent.locks.ReentrantLock;

/** FAWE's relighter on Soulshale: nothing to do, the server relights every changed block itself. */
final class ServerRelighter implements Relighter {
    static final ServerRelighter INSTANCE = new ServerRelighter();

    private final ReentrantLock lock = new ReentrantLock();

    private ServerRelighter() {}

    @Override
    public boolean addChunk(int cx, int cz, byte[] skipReason, int bitmask) {
        return false;
    }

    @Override
    public void addLightUpdate(int x, int y, int z) {
        // The server relights changed blocks.
    }

    @Override
    public void fixLightingSafe(boolean sky) {
        // The server relights changed blocks.
    }

    @Override
    public void clear() {
        // Nothing is kept.
    }

    @Override
    public void removeLighting() {
        // The server keeps light itself.
    }

    @Override
    public void fixBlockLighting() {
        // The server relights changed blocks.
    }

    @Override
    public void fixSkyLighting() {
        // The server relights changed blocks.
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public ReentrantLock getLock() {
        return lock;
    }

    @Override
    public boolean isFinished() {
        return true;
    }

    @Override
    public void close() {
        // Nothing is kept.
    }
}
