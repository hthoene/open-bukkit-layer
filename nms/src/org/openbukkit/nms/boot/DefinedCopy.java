// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms.boot;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The class cache's copy of Mojang's classes as {@link MojangLoader} defines them ({@code
 * openbukkit.jvm.class-cache.mojang}: set by openbukkit-jvm while the JVM maps the class cache they
 * were written with, so they match this layer, these jars and these JVM options). The loader
 * defines a class from here instead of reading and changing the original again, and the JVM then
 * shares it from the archive (it matches a class to its archived copy by the exact bytes defined).
 */
final class DefinedCopy {
    private final ZipFile jar;
    /** Per jar of Mojang's: whether it is unsigned (only then a class of it may come from here). */
    private final Map<URL, Boolean> unsigned = new ConcurrentHashMap<>();

    private DefinedCopy(ZipFile jar) {
        this.jar = jar;
    }

    /** The copy the property names; one without classes when there is none. */
    static DefinedCopy open() {
        String path = System.getProperty("openbukkit.jvm.class-cache.mojang");
        try {
            return new DefinedCopy(path == null || path.isEmpty() ? null : new ZipFile(path));
        } catch (IOException e) {
            return new DefinedCopy(null);
        }
    }

    /**
     * The class file of {@code path} (internal name) from Mojang's jar {@code source} as the
     * loader defined it when the class cache was written. Null when there is no copy of it, the
     * copy does not match its checksum, or the jar is signed (its classes need the signers read
     * with them).
     */
    byte[] get(String path, URL source) {
        if (jar == null || !unsigned.computeIfAbsent(source, DefinedCopy::isUnsigned)) {
            return null;
        }
        ZipEntry entry = jar.getEntry(path + ".class");
        if (entry == null) {
            return null;
        }
        try (InputStream in = jar.getInputStream(entry)) {
            byte[] bytes = in.readAllBytes();
            CRC32 crc = new CRC32();
            crc.update(bytes);
            return crc.getValue() == entry.getCrc() ? bytes : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Whether the jar at {@code url} has no signature files. */
    private static boolean isUnsigned(URL url) {
        try (ZipFile file = new ZipFile(new File(url.toURI()))) {
            return file.stream().noneMatch(e -> {
                String n = e.getName().toUpperCase(Locale.ROOT);
                return n.startsWith("META-INF/")
                        && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"));
            });
        } catch (Exception e) {
            return false;
        }
    }
}
