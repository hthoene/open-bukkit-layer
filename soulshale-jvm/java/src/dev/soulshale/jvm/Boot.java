// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.jvm;

import dev.soulshale.jvm.abi.SsCore;
import java.io.File;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/** Entry point called by the native library once the JVM is up. */
public final class Boot {
    private Boot() {}

    private static volatile JvmPlugin plugin;
    /** The class loader of the main jar; a new one for each load. */
    private static URLClassLoader main;
    /** Whether the native call table holds this class's enable and disable. */
    private static boolean linked;

    /**
     * Called through JNI by the native library: when the server starts the plugin, and again
     * when it loads it anew while it runs ({@code soulshale plugins reload}); then the old Java
     * plugin, already disabled, is unloaded first and a new one loads from the jar on disk.
     *
     * @param host the host's root table ({@code HostRoot})
     * @param id the plugin id
     * @param calls the native call table: enable and disable (written here), then two
     *     functions for measurements
     * @return a status of {@link SsCore.status}
     */
    public static int load(long host, int id, long calls) {
        try {
            if (plugin != null) {
                unload();
            }
            Native.init(host, id, calls);
            Native.loads++;
            if (!linked) {
                MemorySegment table = MemorySegment.ofAddress(calls).reinterpret(4 * 8);
                var lookup = MethodHandles.lookup();
                var type = MethodType.methodType(int.class, MemorySegment.class);
                table.set(ADDRESS, 0, Native.upcall(lookup.findStatic(Boot.class, "enable", type), SsCore.Fn.LifecycleFn));
                table.set(ADDRESS, 8, Native.upcall(lookup.findStatic(Boot.class, "disable", type), SsCore.Fn.LifecycleFn));
                Native.noop = table.get(JAVA_LONG, 16);
                Native.upcallLoop = table.get(JAVA_LONG, 24);
                linked = true;
            }
            // The expanded class path, e.g. for the training run of an AOT cache.
            java.nio.file.Files.writeString(java.nio.file.Path.of(System.getProperty("soulshale.jvm.dir"), "class-path.txt"),
                    System.getProperty("java.class.path"));
            String jar = System.getProperty("soulshale.jvm.main-jar");
            String main = System.getProperty("soulshale.jvm.main-class");
            URLClassLoader loader = new URLClassLoader(
                    "soulshale-jvm-main", new URL[] {new File(jar).toURI().toURL()}, Boot.class.getClassLoader());
            Boot.main = loader;
            Thread.currentThread().setContextClassLoader(loader);
            JvmPlugin created = (JvmPlugin) Class.forName(main, true, loader).getConstructor().newInstance();
            plugin = created;
            created.load();
            return SsCore.status.OK;
        } catch (Throwable t) {
            Native.log(SsCore.log_level.ERROR, "soulshale-jvm: the Java plugin failed to load: " + Native.trace(t));
            return SsCore.status.ERROR;
        }
    }

    /** Drops the old Java plugin (already disabled) and everything that keeps its classes. */
    private static void unload() {
        JvmPlugin old = plugin;
        plugin = null;
        try {
            old.unload();
        } catch (Throwable t) {
            Native.log(SsCore.log_level.WARN, "soulshale-jvm: unloading the Java plugin failed: " + Native.trace(t));
        }
        Native.releaseUpcalls();
        try {
            main.close();
        } catch (java.io.IOException e) {
            // the jar stays open until the loader is collected
        }
        main = null;
        Thread.currentThread().setContextClassLoader(Boot.class.getClassLoader());
    }

    private static int enable(MemorySegment ctx) {
        JvmPlugin plugin = Boot.plugin;
        if (plugin == null) {
            return SsCore.status.ERROR;
        }
        try {
            return plugin.enable(ctx);
        } catch (Throwable t) {
            Native.log(SsCore.log_level.ERROR, "enable failed: " + Native.trace(t));
            return SsCore.status.ERROR;
        }
    }

    private static int disable(MemorySegment ctx) {
        JvmPlugin plugin = Boot.plugin;
        if (plugin == null) {
            return SsCore.status.OK;
        }
        try {
            return plugin.disable(ctx);
        } catch (Throwable t) {
            Native.log(SsCore.log_level.ERROR, "disable failed: " + Native.trace(t));
            return SsCore.status.ERROR;
        }
    }
}
