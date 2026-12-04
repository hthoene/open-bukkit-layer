// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsCore;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import javax.management.ObjectName;

/**
 * Writes the class cache of {@code jvm.class-cache} (#580) after a start that recorded it
 * ({@code -Dsoulshale.jvm.class-cache}, set by soulshale-jvm): a dynamic CDS archive of the
 * classes loaded so far, which later starts map instead of loading them again. The JVM stops
 * for a few seconds while it writes, so it waits until nobody is online. On success the pending
 * key soulshale-jvm wrote next to the archive becomes the archive's key.
 */
final class ClassCache {
    private ClassCache() {}

    /** After the start: the plugins' first tasks load their classes too. */
    private static final long FIRST_MS = 20_000;
    private static final long RETRY_MS = 30_000;

    static void schedule(VServer server) {
        String archive = System.getProperty("soulshale.jvm.class-cache");
        if (archive == null || archive.isEmpty()) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(FIRST_MS);
                while (!server.players.isEmpty() && !server.stopping) {
                    Thread.sleep(RETRY_MS);
                }
            } catch (InterruptedException e) {
                return;
            }
            if (!server.stopping) {
                write(Path.of(archive));
            }
        }, "Bukkit layer class cache");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static void write(Path archive) {
        long start = System.nanoTime();
        try {
            Object out = ManagementFactory.getPlatformMBeanServer().invoke(
                    new ObjectName("com.sun.management:type=DiagnosticCommand"), "vmCds",
                    new Object[] {new String[] {"dynamic_dump", archive.toString()}},
                    new String[] {String[].class.getName()});
            if (!Files.isRegularFile(archive) || Files.size(archive) == 0) {
                Native.log(SsCore.log_level.WARN, "The JVM class cache was not written: " + out);
                return;
            }
            Files.move(archive.resolveSibling("jvm-classes.key.pending"), archive.resolveSibling("jvm-classes.key"),
                    StandardCopyOption.REPLACE_EXISTING);
            Native.log(SsCore.log_level.INFO, "JVM class cache written (" + (Files.size(archive) >> 20) + " MiB in "
                    + (System.nanoTime() - start) / 1_000_000 + " ms): the next starts load the Java classes faster");
        } catch (Throwable t) {
            Native.log(SsCore.log_level.WARN, "The JVM class cache was not written: " + t);
        }
    }
}
