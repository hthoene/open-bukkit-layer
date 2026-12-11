// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The events and packet classes a plugin jar names ({@link Layer}'s scan), kept in {@code
 * cache/event-scan.txt} per jar (path, size, time) and layer jar: reading every class of every
 * plugin jar took about a quarter of loading the plugins at each start (#704). Removed jars drop
 * out when the cache is written.
 */
final class EventScan {
    private final Path file;
    private final String layer;
    private final Map<String, String> known = new HashMap<>();
    private final Map<String, String> used = new HashMap<>();

    private EventScan(Path file, String layer) {
        this.file = file;
        this.layer = layer;
    }

    static EventScan read() {
        Path dir = Path.of(System.getProperty("openbukkit.jvm.dir", "."))
                .toAbsolutePath()
                .normalize();
        EventScan cache = new EventScan(
                dir.resolve("cache").resolve("event-scan.txt"),
                stamp(new File(System.getProperty("openbukkit.jvm.main-jar", ""))));
        try {
            for (String line : Files.readAllLines(cache.file, StandardCharsets.UTF_8)) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    cache.known.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        } catch (IOException e) {
            // first start or no cache: every jar is read
        }
        return cache;
    }

    private static String stamp(File file) {
        return file.getAbsolutePath() + " " + file.length() + " " + file.lastModified();
    }

    private String key(File jar) {
        return (stamp(jar) + " " + layer).replace('\t', ' ').replace('\n', ' ');
    }

    /** Adds what the cache knows of {@code jar} to the sets; false when it knows nothing. */
    boolean get(File jar, Set<Integer> kinds, Set<String> packets) {
        String key = key(jar);
        String hit = known.get(key);
        if (hit == null) {
            return false;
        }
        int bar = hit.indexOf('|');
        if (bar < 0) {
            return false;
        }
        try {
            for (String k : hit.substring(0, bar).split(",")) {
                if (!k.isEmpty()) {
                    kinds.add(Integer.parseInt(k));
                }
            }
        } catch (NumberFormatException e) {
            return false;
        }
        for (String p : hit.substring(bar + 1).split(",")) {
            if (!p.isEmpty()) {
                packets.add(p);
            }
        }
        used.put(key, hit);
        return true;
    }

    /** Remembers what a jar names. */
    void put(File jar, Collection<Integer> kinds, Collection<String> packets) {
        StringBuilder value = new StringBuilder();
        for (Integer k : kinds) {
            value.append(value.isEmpty() ? "" : ",").append(k);
        }
        value.append('|');
        String sep = "";
        for (String p : packets) {
            value.append(sep).append(p);
            sep = ",";
        }
        used.put(key(jar), value.toString().replace('\t', ' ').replace('\n', ' '));
    }

    /** Keeps the results of this start's jars. */
    void write() {
        if (used.equals(known)) {
            return;
        }
        StringBuilder out = new StringBuilder();
        used.forEach((k, v) -> out.append(k).append('\t').append(v).append('\n'));
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, out, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // the next start reads the jars again
        }
    }
}
