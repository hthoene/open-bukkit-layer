/*
 * A thin host for plugin libraries of the C plugin interface (the Open Bukkit Layer or any
 * other), on the bindings jextract generates from soulshale.h (package org.openbukkit.embed.ffi).
 * SPDX-License-Identifier: Apache-2.0
 */
package org.openbukkit.embed;

import java.lang.foreign.Arena;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.openbukkit.embed.ffi.SoulHostRoot;
import org.openbukkit.embed.ffi.SoulStr;
import org.openbukkit.embed.ffi.SoulStrBuf;
import org.openbukkit.embed.ffi.soulshale_h;

/**
 * The root table ({@code SoulHostRoot}) and the interface tables a host offers.
 *
 * <p>Memory: the root table, the interface tables and the callbacks live in the host's arena and
 * stay valid until {@link #close}; strings from the plugin are borrowed for the call and copied
 * by {@link #text}. A callback must not throw: the JVM stops on an exception in an upcall.
 */
public final class Host implements AutoCloseable {
    /** The major version of the C plugin interface. */
    public static final short ABI_MAJOR = 1;

    private static final ThreadLocal<String> LAST_ERROR = new ThreadLocal<>();

    private final Arena arena = Arena.ofShared();
    private final Map<String, Offer> tables = new ConcurrentHashMap<>();
    private final MemorySegment root;

    /** A logger of the plugins' messages. */
    @FunctionalInterface
    public interface Log {
        void log(int plugin, int level, String message);
    }

    /** Creates the root table; {@code log} receives the plugins' messages. */
    public Host(Log log) {
        root = table(SoulHostRoot.layout());
        SoulHostRoot.abi_major(root, ABI_MAJOR);
        SoulHostRoot.abi_minor(root, (short) 0);
        SoulHostRoot.interface_(root, SoulHostRoot.interface_.allocate(this::lookup, arena));
        SoulHostRoot.log(
                root,
                SoulHostRoot.log.allocate((plugin, level, message) -> log.log(plugin, level, text(message)), arena));
        SoulHostRoot.last_error(root, SoulHostRoot.last_error.allocate(Host::lastError, arena));
    }

    /** The root table to pass to a plugin's load hook. */
    public MemorySegment root() {
        return root;
    }

    /** The host's arena: callbacks of interface tables are allocated in it. */
    public Arena arena() {
        return arena;
    }

    /** A zeroed record in the host's arena with its leading {@code size} field set. */
    public MemorySegment table(MemoryLayout layout) {
        MemorySegment table = arena.allocate(layout);
        table.set(ValueLayout.JAVA_INT, 0, (int) layout.byteSize());
        return table;
    }

    private record Offer(MemorySegment table, short minor) {}

    /** Offers an interface table under its name and version. */
    public void provide(String name, short major, short minor, MemorySegment table) {
        tables.put(name + "/" + major, new Offer(table, minor));
    }

    /** Records this thread's last error for {@code last_error} and returns the status ERROR. */
    public static int fail(String message) {
        LAST_ERROR.set(message);
        return soulshale_h.SOUL_STATUS_ERROR();
    }

    /** Copies a string ({@code SoulStr}) the plugin passed. */
    public static String text(MemorySegment str) {
        long len = SoulStr.len(str);
        if (len == 0) {
            return "";
        }
        return new String(SoulStr.ptr(str).reinterpret(len).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_8);
    }

    /**
     * Writes a string into the plugin's {@code SoulStrBuf}; BUFFER_TOO_SMALL (with the needed
     * length) when it does not fit.
     */
    public static int writeText(MemorySegment out, String value) {
        MemorySegment buf = out.reinterpret(SoulStrBuf.sizeof());
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        SoulStrBuf.len(buf, bytes.length);
        if (bytes.length > SoulStrBuf.cap(buf)) {
            return soulshale_h.SOUL_STATUS_BUFFER_TOO_SMALL();
        }
        MemorySegment.copy(
                bytes, 0, SoulStrBuf.ptr(buf).reinterpret(bytes.length), ValueLayout.JAVA_BYTE, 0, bytes.length);
        return soulshale_h.SOUL_STATUS_OK();
    }

    private MemorySegment lookup(int plugin, MemorySegment name, short major, short minMinor, MemorySegment minorOut) {
        Offer offer = tables.get(text(name) + "/" + major);
        if (offer == null || Short.toUnsignedInt(offer.minor()) < Short.toUnsignedInt(minMinor)) {
            return MemorySegment.NULL;
        }
        if (!minorOut.equals(MemorySegment.NULL)) {
            minorOut.reinterpret(Short.BYTES).set(ValueLayout.JAVA_SHORT, 0, offer.minor());
        }
        return offer.table();
    }

    private static int lastError(MemorySegment out) {
        String message = LAST_ERROR.get();
        return message == null ? soulshale_h.SOUL_STATUS_NOT_FOUND() : writeText(out, message);
    }

    /** Frees the tables and callbacks; only after every plugin of the host stopped. */
    @Override
    public void close() {
        arena.close();
    }
}
