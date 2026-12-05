// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.persistence;

/**
 * Compatibility name of persistent data containers that know whether they changed (Paper's
 * chunk containers, {@code ChunkAccess.persistentDataContainer} in NMS mode).
 */
public abstract class DirtyCraftPersistentDataContainer extends CraftPersistentDataContainer {
    private boolean dirty;

    protected DirtyCraftPersistentDataContainer() {}

    /** Whether it changed since it was last marked clean. */
    public boolean dirty() {
        return dirty;
    }

    /** Marks it changed or clean. */
    public void dirty(boolean dirty) {
        this.dirty = dirty;
    }
}
