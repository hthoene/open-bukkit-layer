// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.function.DoubleConsumer;

/** A value of a native event other plugins of the server write too, see {@link Events.State#follow}. */
final class Followed {
    private final MemorySegment record;
    private final ValueLayout layout;
    private final long at;
    private final DoubleConsumer set;
    /** As the last stage left it. */
    private double left;

    Followed(MemorySegment record, ValueLayout layout, long at, DoubleConsumer set) {
        this.record = record;
        this.layout = layout;
        this.at = at;
        this.set = set;
        left = now();
    }

    double now() {
        return switch (layout) {
            case ValueLayout.OfInt i -> record.get(i, at);
            case ValueLayout.OfFloat f -> record.get(f, at);
            case ValueLayout.OfDouble d -> record.get(d, at);
            case ValueLayout.OfLong l -> record.get(l, at);
            default -> throw new IllegalArgumentException(layout.toString());
        };
    }

    /** After a stage: what is there now is no other plugin's change. */
    void keepNow() {
        left = now();
    }

    /** Before a stage: what another plugin set since the last one goes to the Bukkit event. */
    void read() {
        double now = now();
        if (Double.compare(now, left) != 0) {
            try {
                set.accept(now);
            } catch (IllegalArgumentException ex) {
                // no value of the Bukkit event, which keeps its own
            }
        }
    }

    /**
     * One of an event's flag bytes other plugins write too (a block to blow up, a drop to add):
     * the layer clears it when {@code on} is false and sets it again only when it cleared it
     * itself ({@code cleared}). The caller asks {@link #restored} before the listeners run.
     */
    static void keep(MemorySegment flags, int i, boolean on, boolean[] cleared) {
        if (on && cleared[i]) {
            flags.set(ValueLayout.JAVA_BYTE, i, (byte) 1);
            cleared[i] = false;
        } else if (!on && flags.get(ValueLayout.JAVA_BYTE, i) != 0) {
            flags.set(ValueLayout.JAVA_BYTE, i, (byte) 0);
            cleared[i] = true;
        }
    }

    /** Whether another plugin set the flag again the layer cleared: that decides from here on. */
    static boolean restored(MemorySegment flags, int i, boolean[] cleared) {
        if (!cleared[i] || flags.get(ValueLayout.JAVA_BYTE, i) == 0) {
            return false;
        }
        cleared[i] = false;
        return true;
    }
}
