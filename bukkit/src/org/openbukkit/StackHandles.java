// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.ToLongFunction;
import org.bukkit.Material;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.jvm.Native;

/**
 * The server's handles of stacks with components that one inventory write lends to the host. The
 * handles of the last stacks written stay for the next write (a menu filled again and again), so
 * that only a stack not written lately goes through SNBT. The host copies the stack of a handle
 * into the slot and nothing changes a kept handle's stack, so slots never share one.
 *
 * <p>A stack is known by its state: type, amount and the {@link VItemMeta} object, which never
 * changes while a stack holds it ({@link VItemStack}), so a changed stack is another one. A
 * handle is not released while a write uses it, on any thread.
 */
final class StackHandles implements AutoCloseable {
    /** How many handles stay: a few full menus. */
    private static final int KEPT = 256;
    /** The longest SNBT whose handle stays: full containers and plugins' stored items do not. */
    private static final int KEPT_LENGTH = 4096;

    /** A stack's state; compares its meta by identity. */
    private record Key(Material type, int amount, VItemMeta meta) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && k.meta == meta && k.amount == amount && k.type == type;
        }

        @Override
        public int hashCode() {
            return (System.identityHashCode(meta) * 31 + amount) * 31 + type.ordinal();
        }
    }

    private static final class Entry {
        final long handle;
        final boolean kept;
        /** How many writes use it now. */
        int users = 1;

        Entry(long handle, boolean kept) {
            this.handle = handle;
            this.kept = kept;
        }
    }

    /** By last use; also the lock of its entries. */
    private static final LinkedHashMap<Key, Entry> LAST = new LinkedHashMap<>(16, 0.75f, true);

    private final List<Entry> used;
    private final ToLongFunction<String> make;

    /** For a write of up to {@code stacks} stacks; {@code make} gives a new handle for SNBT or fails. */
    StackHandles(int stacks, ToLongFunction<String> make) {
        used = new ArrayList<>(stacks);
        this.make = make;
    }

    /**
     * The handle of a stack, valid until {@link #close}; 0 (the empty stack) for none. Fails for
     * a stack the server refuses. Uses the thread's scratch memory.
     */
    long of(VItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return SoulCore.ITEM_STACK_EMPTY;
        }
        Key key = new Key(stack.getType(), stack.getAmount(), stack.sharedMeta());
        synchronized (LAST) {
            Entry e = LAST.get(key);
            if (e != null) {
                e.users++;
                used.add(e);
                return e.handle;
            }
        }
        // from the key, not the stack: a handle never outlives the state it is known by
        String snbt = VItemStack.snbtOf(key.type, key.amount, key.meta);
        Native.scratch();
        Entry e = new Entry(make.applyAsLong(snbt), snbt.length() <= KEPT_LENGTH);
        used.add(e);
        if (e.kept) {
            keep(key, e);
        }
        return e.handle;
    }

    private static void keep(Key key, Entry e) {
        synchronized (LAST) {
            // The map's own use of it, until it leaves the map.
            e.users++;
            Entry other = LAST.put(key, e);
            if (other != null) {
                leave(other);
            }
            Iterator<Entry> oldest = LAST.values().iterator();
            while (LAST.size() > KEPT) {
                Entry old = oldest.next();
                oldest.remove();
                leave(old);
            }
        }
    }

    /** One use less; the last one releases the handle. */
    private static void leave(Entry e) {
        if (--e.users == 0) {
            Api.release(e.handle);
        }
    }

    @Override
    public void close() {
        if (used.isEmpty()) {
            return;
        }
        synchronized (LAST) {
            used.forEach(StackHandles::leave);
        }
        used.clear();
    }
}
