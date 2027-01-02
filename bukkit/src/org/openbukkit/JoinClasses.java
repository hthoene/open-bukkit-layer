// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.bukkit.entity.EntityType;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.boot.LayerLoader;
import org.openbukkit.jvm.Native;

/**
 * The classes the first joins load. Loading them took about half of the first join's time on the
 * server thread, and the classes of entities ({@link VEntityBase#typed}) as much of the first
 * ticks of its world. So the first session with a set of plugins notes them in {@code
 * cache/join-classes.txt}, and later starts load them in the background ({@link WarmUp}). They are
 * only loaded, not initialized: no code of a plugin runs earlier than on Paper.
 */
final class JoinClasses {
    private JoinClasses() {}

    /** How long after the first login classes are noted: its join and the first ticks around it. */
    private static final long WINDOW_MS = 30_000;
    /** More than a first join loads with many plugins. */
    private static final int MOST = 5_000;

    private static final char SHARED = 's';
    private static final char PLUGIN = 'p';
    private static final char ENTITY = 'e';

    /** Whether the next login starts a list: there is none for these jars yet. */
    private static volatile boolean wanted;
    /** The list while classes are noted, else null. */
    private static volatile Set<String> noted;

    private static volatile boolean joined;

    /** Loads the noted classes, or has them noted from the next login on. Runs in the background. */
    static void prepare() {
        List<String> lines;
        try {
            lines = Files.readAllLines(file(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            lines = List.of();
        }
        if (lines.isEmpty() || !lines.get(0).equals(key())) {
            wanted = true;
            return;
        }
        long start = System.nanoTime();
        int loaded = load(lines.subList(1, lines.size()));
        Native.log(
                SoulCore.LOG_LEVEL_DEBUG,
                "Loaded " + loaded + " of " + (lines.size() - 1) + " classes of the first joins in "
                        + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    /** Loads the classes of a list, without the ones that are gone; returns how many it loaded. */
    static int load(List<String> lines) {
        Map<String, VPluginClassLoader> plugins = new java.util.HashMap<>();
        for (VPluginClassLoader loader : VPluginClassLoader.ALL) {
            plugins.put(loader.getConfiguration().getName(), loader);
        }
        int loaded = 0;
        for (String line : lines) {
            if (Layer.server == null || Layer.server.stopping) {
                break;
            }
            try {
                String name = line.substring(1);
                switch (line.charAt(0)) {
                    case SHARED -> Class.forName(name, false, JoinClasses.class.getClassLoader());
                    case PLUGIN -> {
                        int tab = name.indexOf('\t');
                        Class.forName(name.substring(tab + 1), false, plugins.get(name.substring(0, tab)));
                    }
                    case ENTITY -> VEntityBase.typed(EntityType.valueOf(name));
                    default -> throw new IllegalArgumentException(line);
                }
                loaded++;
            } catch (Exception | LinkageError e) {
                // the first join loads it, or meets the error, where it needs it
            }
        }
        return loaded;
    }

    /** A player logs in: with no list yet, what loads from now on is noted for a while. */
    static void login() {
        if (!wanted) {
            return;
        }
        synchronized (JoinClasses.class) {
            if (!wanted) {
                return;
            }
            wanted = false;
        }
        Set<String> names = Collections.synchronizedSet(new LinkedHashSet<>());
        noted = names;
        hook(name -> note(SHARED, name));
        Thread thread = new Thread(
                () -> {
                    try {
                        Thread.sleep(WINDOW_MS);
                    } catch (InterruptedException e) {
                        return;
                    }
                    hook(null);
                    noted = null;
                    if (joined) {
                        write(names);
                    } else {
                        wanted = true; // it was refused: the next one
                    }
                },
                "Open Bukkit Layer join classes");
        thread.setDaemon(true);
        thread.start();
    }

    /** A player joined. */
    static void joined() {
        joined = true;
    }

    /** The loader of a plugin defined a class. */
    static void defined(String plugin, String name) {
        if (noted != null) {
            note(PLUGIN, plugin + "\t" + name);
        }
    }

    /** The class of an entity type was generated. */
    static void generated(EntityType type) {
        if (noted != null) {
            note(ENTITY, type.name());
        }
    }

    private static void note(char kind, String name) {
        Set<String> names = noted;
        if (names != null && names.size() < MOST) {
            names.add(kind + name);
        }
    }

    /** What the loaders of the layer and of Mojang's classes tell about each class they define. */
    private static void hook(java.util.function.Consumer<String> defined) {
        if (JoinClasses.class.getClassLoader() instanceof LayerLoader loader) {
            loader.onDefined(defined);
        }
        NmsMode.onDefined(defined);
    }

    private static void write(Set<String> names) {
        List<String> lines = new ArrayList<>();
        lines.add(key());
        synchronized (names) {
            lines.addAll(names);
        }
        Path file = file();
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Native.log(SoulCore.LOG_LEVEL_DEBUG, "The classes of the first joins were not written: " + e);
        }
    }

    private static Path file() {
        return Path.of(System.getProperty("openbukkit.jvm.dir", "."))
                .toAbsolutePath()
                .normalize()
                .resolve("cache")
                .resolve("join-classes.txt");
    }

    /** Names the layer and the plugins by jar, size and time: with others, other classes load. */
    private static String key() {
        StringBuilder jars = new StringBuilder();
        Stream.concat(
                        Stream.of(new File(System.getProperty("openbukkit.jvm.main-jar", ""))),
                        VPluginClassLoader.ALL.stream()
                                .map(VPluginClassLoader::jar)
                                .sorted())
                .forEach(jar -> jars.append(jar.getName())
                        .append(' ')
                        .append(jar.length())
                        .append(' ')
                        .append(jar.lastModified())
                        .append('\n'));
        return "# " + java.util.UUID.nameUUIDFromBytes(jars.toString().getBytes(StandardCharsets.UTF_8));
    }
}
