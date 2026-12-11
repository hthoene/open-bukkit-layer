// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.concurrentutil.util;

/**
 * The priorities of Paper's chunk tasks, most urgent first ({@code PlatformHooks.scheduleChunkLoad}).
 * Soulshale's chunk loads take their own order; the priority is not looked at.
 */
public enum Priority {
    COMPLETING,
    BLOCKING,
    HIGHEST,
    HIGHER,
    HIGH,
    NORMAL,
    LOW,
    LOWER,
    LOWEST,
    IDLE;

    public boolean isHigherPriority(Priority than) {
        return ordinal() < than.ordinal();
    }

    public boolean isLowerPriority(Priority than) {
        return ordinal() > than.ordinal();
    }
}
