// SPDX-License-Identifier: GPL-3.0-only
package org.spigotmc;

/**
 * Compatibility name: the distance at which players are sent an entity. Soulshale has no
 * per-category ranges of its own: it tracks every entity at its type's Vanilla range, which is
 * the range the caller passes in.
 */
public final class TrackingRange {
    private TrackingRange() {}

    public static int getEntityTrackingRange(net.minecraft.world.entity.Entity entity, int defaultRange) {
        return defaultRange;
    }
}
