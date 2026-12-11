// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.jvm;

import java.lang.foreign.MemorySegment;

/** The Java side of a native Soulshale plugin hosted by openbukkit-jvm. */
public interface JvmPlugin {
    /** Called once while the server loads plugins: register commands, events, services. */
    void load() throws Exception;

    /** The plugin's {@code enable} callback with its context. */
    default int enable(MemorySegment ctx) {
        return 0;
    }

    /** The plugin's {@code disable} callback with its context. */
    default int disable(MemorySegment ctx) {
        return 0;
    }

    /**
     * Called after {@code disable} when the server loads the Java plugin anew (a new instance
     * from a new class loader replaces this one): end the threads and drop what would keep this
     * plugin's classes alive.
     */
    default void unload() {}
}
