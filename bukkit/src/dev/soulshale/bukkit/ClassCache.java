// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsCore;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Writes the class cache of {@code jvm.class-cache} (#580) after a start that recorded it
 * ({@code -Dsoulshale.jvm.class-cache}, set by soulshale-jvm): a CDS archive of the classes
 * loaded so far, which later starts map instead of loading them again. soulshale-jvm records the
 * loaded classes ({@code jvm-classes.classlist}) and this JVM's options ({@code jvm-classes.args})
 * next to the archive; a separate {@code java -Xshare:dump} process with these options writes it.
 * This JVM never dumps itself: HotSpot crashes at the next lambda it links after a
 * {@code VM.cds dynamic_dump} (#603). The dump takes a few seconds of a core, so it waits until
 * nobody is online. On success the pending key soulshale-jvm wrote next to the archive becomes
 * the archive's key.
 */
final class ClassCache {
    private ClassCache() {}

    /** After the start: the plugins' first tasks load their classes too. */
    private static final long FIRST_MS = 20_000;
    private static final long RETRY_MS = 30_000;
    /** The longest the dump process may take. */
    private static final long DUMP_TIMEOUT_S = 300;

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
        Path list = archive.resolveSibling("jvm-classes.classlist");
        // A copy of the recorded list: this JVM goes on appending to it.
        Path snapshot = archive.resolveSibling("jvm-classes.classlist.dump");
        Path tmp = archive.resolveSibling("jvm-classes.jsa.tmp");
        Path log = archive.resolveSibling("jvm-classes.log");
        try {
            boolean windows = File.separatorChar == '\\';
            List<String> command = new ArrayList<>();
            command.add(Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString());
            command.addAll(Files.readAllLines(archive.resolveSibling("jvm-classes.args")));
            command.add("-Xshare:dump");
            command.add("-XX:SharedClassListFile=" + snapshot);
            command.add("-XX:SharedArchiveFile=" + tmp);
            byte[] recorded = Files.readAllBytes(list);
            int end = recorded.length;
            while (end > 0 && recorded[end - 1] != '\n') {
                end--; // a line this JVM is writing right now
            }
            Files.write(snapshot, java.util.Arrays.copyOf(recorded, end));
            Files.deleteIfExists(tmp);
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile())
                    .start();
            boolean done = process.waitFor(DUMP_TIMEOUT_S, TimeUnit.SECONDS);
            if (!done) {
                process.destroyForcibly();
            }
            Files.deleteIfExists(snapshot);
            if (!done || process.exitValue() != 0 || !Files.isRegularFile(tmp) || Files.size(tmp) == 0) {
                Files.deleteIfExists(tmp);
                Native.log(SsCore.log_level.WARN, "The JVM class cache was not written ("
                        + (done ? "exit code " + process.exitValue() : "timed out") + "), see " + log);
                return;
            }
            Files.move(tmp, archive, StandardCopyOption.REPLACE_EXISTING);
            Files.move(archive.resolveSibling("jvm-classes.key.pending"), archive.resolveSibling("jvm-classes.key"),
                    StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(log);
            Native.log(SsCore.log_level.INFO, "JVM class cache written (" + (Files.size(archive) >> 20) + " MiB in "
                    + (System.nanoTime() - start) / 1_000_000 + " ms): the next starts load the Java classes faster");
        } catch (Throwable t) {
            Native.log(SsCore.log_level.WARN, "The JVM class cache was not written: " + t);
        }
    }
}
