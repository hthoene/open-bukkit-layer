// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import dev.vanillite.bukkit.boot.LayerLoader;
import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.MemorySegment;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipInputStream;

/**
 * NMS mode: plugins that use Minecraft's internals ({@code net.minecraft.*}, CraftBukkit) get
 * Mojang's real classes from the server jar on the user's machine, on top of Vanillite (the
 * {@code nms} module, {@code dev.vanillite.nms}). It starts only when an installed plugin refers
 * to them ({@link #wanted}) or {@code nms = "on"}; otherwise nothing of it is loaded.
 *
 * <p>This class has no reference to Mojang's or the NMS module's classes; {@link NmsBridge} has
 * and is only loaded once Mojang's loader is attached.
 */
public final class NmsMode {
    private NmsMode() {}

    private static volatile boolean attached;
    private static volatile boolean running;
    private static volatile String off = "no installed plugin uses Minecraft's internals";
    private static CompletableFuture<Void> bootstrap;

    /** Whether the shadow server runs (CraftBukkit handles work). */
    public static boolean running() {
        return running;
    }

    /** Throws when NMS mode is not running: for the CraftBukkit members that need it. */
    public static void require(String what) {
        if (!running) {
            throw new UnsupportedOperationException("Vanillite: " + what + " needs Minecraft's internals (NMS mode), "
                    + "which are off: " + off);
        }
    }

    /** Reflective names (dotted strings) a jar needs before it counts: version checks use a few, NBT-API-like libraries dozens. */
    private static final int REFLECTED = 20;

    /**
     * Why a plugin jar needs Minecraft's internals, null when it does not: a class reference to
     * {@code net/minecraft/} or an unversioned CraftBukkit class the layer does not have without
     * NMS mode (also in nested jars), or at least {@value #REFLECTED} such class names as strings
     * (reflection). Packages of old versions ({@code v1_20_R3}) do not count.
     */
    static String usesInternals(File jar) {
        java.util.Set<String> reflected = new java.util.TreeSet<>();
        try (JarFile file = new JarFile(jar)) {
            for (JarEntry e : java.util.Collections.list(file.entries())) {
                if (e.getName().endsWith(".class")) {
                    try (InputStream in = file.getInputStream(e)) {
                        String hit = scan(in.readAllBytes(), reflected);
                        if (hit != null) {
                            return e.getName() + " -> " + hit;
                        }
                    }
                } else if (e.getName().endsWith(".jar")) {
                    try (ZipInputStream nested = new ZipInputStream(file.getInputStream(e))) {
                        for (var n = nested.getNextEntry(); n != null; n = nested.getNextEntry()) {
                            if (n.getName().endsWith(".class")) {
                                String hit = scan(nested.readAllBytes(), reflected);
                                if (hit != null) {
                                    return e.getName() + "!" + n.getName() + " -> " + hit;
                                }
                            }
                        }
                    }
                }
            }
        } catch (IOException e) {
            return null;
        }
        return reflected.size() >= REFLECTED ? reflected.size() + " reflective names, e.g. " + reflected.iterator().next() : null;
    }

    private static final String[] MARKERS = {"net/minecraft/", "org/bukkit/craftbukkit/", "net.minecraft.", "org.bukkit.craftbukkit."};

    /** The first internal class a class file links to, null without one; reflective names go to {@code reflected}. */
    private static String scan(byte[] cls, java.util.Set<String> reflected) {
        String text = new String(cls, StandardCharsets.ISO_8859_1);
        for (String marker : MARKERS) {
            boolean dotted = marker.indexOf('/') < 0;
            for (int at = text.indexOf(marker); at >= 0; at = text.indexOf(marker, at + 1)) {
                int end = at + marker.length();
                while (end < text.length() && (Character.isJavaIdentifierPart(text.charAt(end))
                        || text.charAt(end) == (dotted ? '.' : '/') || text.charAt(end) == '$')) {
                    end++;
                }
                String name = text.substring(at, end).replace('.', '/');
                if (name.matches(".*/v1_\\d+_R\\d+(/.*)?") || name.endsWith("/") || name.lastIndexOf('/') < 0
                        || !Character.isUpperCase(name.charAt(name.lastIndexOf('/') + 1))) {
                    // an old version's package or a package prefix
                    continue;
                }
                if (name.startsWith("org/bukkit/craftbukkit/CraftServer")
                        || name.startsWith("org/bukkit/craftbukkit/entity/CraftHumanEntity")) {
                    // the layer has these names without NMS (LuckPerms' permission field, Paper detection)
                    continue;
                }
                if (dotted) {
                    reflected.add(name);
                } else {
                    return name;
                }
            }
        }
        return null;
    }

    /**
     * Decides at load whether NMS mode starts ({@code setting}: auto, on, off) and, if so,
     * attaches Mojang's loader and runs Mojang's static bootstrap in the background.
     */
    static void load(List<File> jars, String setting) {
        String mode = setting == null ? "auto" : setting.toLowerCase(Locale.ROOT);
        if (mode.equals("off")) {
            off = "nms = \"off\" in plugins/bukkit/config.toml";
            return;
        }
        List<String> reasons = new ArrayList<>();
        if (mode.equals("auto")) {
            for (File jar : jars) {
                String hit = usesInternals(jar);
                if (hit != null) {
                    reasons.add(jar.getName() + " (" + hit + ")");
                }
            }
            if (reasons.isEmpty()) {
                return;
            }
        } else {
            reasons.add("nms = \"on\"");
        }
        if (!(NmsMode.class.getClassLoader() instanceof LayerLoader loader)) {
            off = "the layer runs from the JVM's class path (jvm.class-path); NMS mode needs the default";
            Native.log(Abi.log_level.WARN, "NMS mode is off: " + off);
            return;
        }
        long start = System.nanoTime();
        try {
            URL[] urls = classPath();
            URLClassLoader boot = new URLClassLoader("vanillite-nms-boot", new URL[] {urls[0]}, loader.own());
            Class<?> type = boot.loadClass("dev.vanillite.nms.boot.MojangLoader");
            ClassLoader mojang = (ClassLoader) type.getConstructor(URL[].class, ClassLoader.class).newInstance(urls, loader.own());
            java.lang.invoke.MethodHandle owns = java.lang.invoke.MethodHandles.publicLookup().findStatic(type, "owns",
                    java.lang.invoke.MethodType.methodType(boolean.class, String.class));
            Predicate<String> owned = name -> {
                try {
                    return (boolean) owns.invokeExact(name);
                } catch (Throwable t) {
                    return false;
                }
            };
            loader.attach(mojang, owned);
            attached = true;
        } catch (Throwable t) {
            off = "Mojang's classes could not be loaded: " + t;
            Native.log(Abi.log_level.ERROR, "NMS mode is off: " + Native.trace(t));
            return;
        }
        Native.log(Abi.log_level.INFO, "NMS mode for " + String.join(", ", reasons) + ": Mojang's classes attached in "
                + (System.nanoTime() - start) / 1_000_000 + " ms; bootstrapping in the background");
        bootstrap = CompletableFuture.runAsync(NmsBridge::bootstrap, r -> {
            Thread t = new Thread(r, "Vanillite NMS bootstrap");
            t.setDaemon(true);
            t.start();
        });
    }

    /**
     * Before a plugin loads: PacketEvents (also shaded into a plugin) reads Mojang's server
     * object in {@code onLoad}, so such a plugin waits for the bootstrap that creates it. Other
     * plugins load while the bootstrap runs.
     */
    static void beforeLoad(File jar) {
        if (!attached || bootstrap.isDone()) {
            return;
        }
        try (JarFile file = new JarFile(jar)) {
            boolean packetEvents = file.stream().anyMatch(e -> e.getName().endsWith("/SpigotReflectionUtil.class"));
            if (!packetEvents) {
                return;
            }
        } catch (IOException e) {
            return;
        }
        long start = System.nanoTime();
        try {
            bootstrap.join();
        } catch (Throwable t) {
            // enable() reports it
            return;
        }
        Native.log(Abi.log_level.INFO, "NMS mode: " + jar.getName() + " waited " + (System.nanoTime() - start) / 1_000_000
                + " ms for Mojang's bootstrap (PacketEvents reads the server while it loads)");
    }

    /** Starts the shadow server at enable (before any plugin's {@code onEnable}). */
    static void enable() {
        if (!attached) {
            return;
        }
        long start = System.nanoTime();
        try {
            bootstrap.join();
            long booted = System.nanoTime();
            List<String> differences = NmsBridge.start();
            if (!differences.isEmpty()) {
                off = "Mojang's registries differ from Vanillite's: " + String.join("; ", differences);
                Native.log(Abi.log_level.ERROR, "NMS mode is off: " + off);
                return;
            }
            running = true;
            // The bootstrap leaves much garbage (data pack parsing): collect it once so the heap
            // shrinks back instead of staying at its peak.
            System.gc();
            Native.log(Abi.log_level.INFO, "NMS mode: shadow server ready in " + (System.nanoTime() - start) / 1_000_000
                    + " ms (waited " + (booted - start) / 1_000_000 + " ms for the bootstrap)");
        } catch (Throwable t) {
            off = "the shadow server failed to start: " + t;
            Native.log(Abi.log_level.ERROR, "NMS mode is off: " + Native.trace(t));
        }
    }

    /** The mirror of an entity ({@code CraftEntity.getHandle()}). */
    public static Object handle(Object entity) {
        return NmsBridge.handle((VEntity) entity);
    }

    /** The shadow level of a world ({@code CraftWorld.getHandle()}). */
    public static Object level(Object world) {
        return NmsBridge.level((VWorld) world);
    }

    /** The shadow server ({@code CraftServer.getServer()}). */
    public static Object server() {
        return NmsBridge.server();
    }

    /** Mojang's command source of a sender ({@code VanillaCommandWrapper.getListener}). */
    public static Object commandSource(org.bukkit.command.CommandSender sender) {
        return NmsBridge.commandSource(sender);
    }

    /** Mojang's block state of a state id ({@code CraftBlockState.getHandle()}). */
    public static Object blockState(int id) {
        return NmsBridge.blockState(id);
    }

    /** Mojang's copy of a Bukkit item stack. */
    public static Object toMojang(org.bukkit.inventory.ItemStack stack) {
        return NmsBridge.toMojang(stack);
    }

    /** The Bukkit copy of Mojang's item stack. */
    public static org.bukkit.inventory.ItemStack toBukkit(Object stack) {
        return NmsBridge.toBukkit(stack);
    }

    /** The server's copy of a Bukkit item stack ({@code CraftItemStack.asCraftCopy}). */
    public static org.bukkit.inventory.ItemStack copy(org.bukkit.inventory.ItemStack stack) {
        return stack == null ? VItemStack.empty() : VItemStack.of(stack);
    }

    /** A player joined: its mirror exists from now on (Mojang's player list shows every player). */
    static void joined(UUID player) {
        if (running) {
            try {
                NmsBridge.joined(player);
            } catch (Throwable t) {
                Native.log(Abi.log_level.ERROR, "NMS mode: no mirror for player " + player + ": " + Native.trace(t));
            }
        }
    }

    /** A player left. */
    static void quit(UUID player) {
        if (running) {
            NmsBridge.quit(player);
        }
    }

    /**
     * The class path of Mojang's loader: the NMS module's jar, then the inner server jar and the
     * libraries of Mojang's server jar (Vanillite's cached copy), unpacked once into
     * {@code libraries/minecraft/<sha1>/}.
     */
    private static URL[] classPath() throws Exception {
        Path dir = Path.of(System.getProperty("vanillite.jvm.dir")).toAbsolutePath().normalize();
        Path module = dir.resolve("nms.jar");
        if (!Files.isRegularFile(module)) {
            throw new IOException("missing " + module);
        }
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(4096);
        int status = Host.vanilla_server_jar(Native.plugin, buf);
        if (status != Abi.status.OK) {
            throw new IOException("the server has no Minecraft server jar (status " + status + ")");
        }
        Path jar = Path.of(Native.string(buf, true));
        String name = jar.getFileName().toString().replaceAll("\\.jar$", "");
        Path out = dir.resolve("libraries").resolve("minecraft").resolve(name);
        if (!Files.isRegularFile(out.resolve(".complete"))) {
            unpack(jar, out);
        }
        List<URL> urls = new ArrayList<>();
        urls.add(module.toUri().toURL());
        try (var files = Files.walk(out)) {
            List<Path> jars = files.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
            for (Path p : jars) {
                if (p.toString().contains("versions")) {
                    urls.add(1, p.toUri().toURL());
                } else {
                    urls.add(p.toUri().toURL());
                }
            }
        }
        return urls.toArray(URL[]::new);
    }

    /** Unpacks the inner server jar and the libraries of Mojang's bundler jar. */
    private static void unpack(Path jar, Path out) throws IOException {
        Path tmp = out.resolveSibling(out.getFileName() + ".tmp");
        if (Files.exists(tmp)) {
            try (var files = Files.walk(tmp)) {
                for (Path p : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        try (JarFile file = new JarFile(jar.toFile())) {
            for (JarEntry e : java.util.Collections.list(file.entries())) {
                String n = e.getName();
                if (e.isDirectory() || !n.endsWith(".jar")
                        || !(n.startsWith("META-INF/versions/") || n.startsWith("META-INF/libraries/"))) {
                    continue;
                }
                Path to = tmp.resolve(n.substring("META-INF/".length())).normalize();
                if (!to.startsWith(tmp)) {
                    continue;
                }
                Files.createDirectories(to.getParent());
                try (InputStream in = file.getInputStream(e)) {
                    Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        Files.createFile(tmp.resolve(".complete"));
        Files.move(tmp, out, StandardCopyOption.ATOMIC_MOVE);
    }
}
