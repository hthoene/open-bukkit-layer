// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.World;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/** Server methods around the worlds: the loaded worlds, creating, finding and unloading them, and the plugin manager they fire their events through. */
public abstract class VServerWorlds extends VServerAccess {
    protected VServerWorlds() {}

    final List<VWorld> worlds = new ArrayList<>();

    VPluginManager pluginManager;

    /** Reads the worlds from the host (once the worlds exist). */
    void discoverWorlds() {
        worlds.clear();
        Api.refreshWorlds();
        List<Long> handles = new ArrayList<>();
        Native.forEach(sink -> SoulWorlds.list(Native.plugin, sink), item -> handles.add(Native.handle(item, 0)));
        for (long handle : handles) {
            var s = Native.scratch();
            String[] name = {null};
            boolean[] extra = {false};
            Native.forEach(sink -> SoulWorlds.info(Native.plugin, s.world(handle), sink), info -> {
                int flags = info.get(JAVA_INT, SoulWorlds.WorldInfo.flags);
                if ((flags & SoulWorlds.world_flag.LOADED) != 0) {
                    name[0] = Native.string(info.asSlice(SoulWorlds.WorldInfo.dimension, SoulCore.Str.SIZE));
                    extra[0] = (flags & SoulWorlds.world_flag.EXTRA) != 0;
                }
            });
            int id = Native.index(handle);
            while (worlds.size() <= id) {
                worlds.add(null);
            }
            if (name[0] != null) {
                try {
                    worlds.set(id, (VWorld) VWorld.NEW.invokeExact(id, name[0], VWorld.defaultName(name[0], extra[0])));
                } catch (Throwable t) {
                    throw Native.rethrow(t);
                }
            }
        }
    }

    VWorld world(int id) {
        return id >= 0 && id < worlds.size() ? worlds.get(id) : null;
    }

    // ----- Worlds

    @Override
    public List<World> getWorlds() {
        List<World> out = new ArrayList<>(worlds.size());
        for (VWorld w : worlds) {
            if (w != null) {
                out.add(w);
            }
        }
        return out;
    }

    /**
     * Creates an extra world, or loads the one its folder holds, as the server's {@code world_create}
     * does: the world is usable from the next tick on. The creator's chunk generator (and biome
     * provider) generates a new world as the named generator {@code bukkit:<its plugin>}.
     */
    @Override
    public World createWorld(org.bukkit.WorldCreator creator) {
        // As Paper: a creator key of another namespace (WorldCreator.ofKey, Iris's iris:<name>) is
        // the dimension's key, a dimension of the default world; else minecraft:<name>
        boolean keyed = !creator.key().getNamespace().equals(org.bukkit.NamespacedKey.MINECRAFT);
        String key =
                keyed ? creator.key().asString() : "minecraft:" + creator.name().toLowerCase(Locale.ROOT);
        World byKey = keyed ? getWorld(creator.key()) : null;
        if (byKey != null) {
            return byKey;
        }
        String name = creator.name();
        World existing = getWorld(name);
        if (existing != null && !keyed) {
            return existing;
        }
        if (keyed) {
            name = WorldNames.paperName(key, name, existing);
        }
        org.bukkit.generator.ChunkGenerator chunkGenerator = creator.generator();
        org.bukkit.generator.BiomeProvider biomeProvider = creator.biomeProvider();
        if (chunkGenerator == null) {
            // As CraftBukkit: the generator bukkit.yml names for the world; plugins that create
            // their worlds again at a start rely on it (Iris)
            Map.Entry<org.bukkit.plugin.Plugin, String> named = namedGenerator(name);
            if (named != null) {
                chunkGenerator = named.getKey().getDefaultWorldGenerator(name, named.getValue());
                if (biomeProvider == null) {
                    biomeProvider = named.getKey().getDefaultBiomeProvider(name, named.getValue());
                }
            }
        }
        String generator = chunkGenerator == null ? null : Generators.forCreator(name, chunkGenerator, biomeProvider);
        if (generator == null && (chunkGenerator != null || biomeProvider != null)) {
            getLogger()
                    .warning("World " + name + ": "
                            + (chunkGenerator == null
                                    ? "a biome provider without a chunk generator is not supported yet"
                                    : "the server has no named world generators")
                            + "; the server's generator is used");
        }
        if (generator == null) {
            generator = switch (creator.type()) {
                case FLAT -> "flat";
                case AMPLIFIED -> "amplified";
                case LARGE_BIOMES -> "large_biomes";
                default -> "normal";
            };
        }
        int environment = switch (creator.environment()) {
            case NETHER -> SoulWorlds.environment.NETHER;
            case THE_END -> SoulWorlds.environment.THE_END;
            default -> SoulWorlds.environment.NORMAL;
        };
        // before the record: asking the plugin may use this thread's scratch
        String dimensionType = WorldStems.dimensionType(name, chunkGenerator);
        int id;
        // Its own memory, not the thread's scratch: the WorldInitEvent of a plugin-generated
        // world runs plugins while the server creates it (initCreated).
        try (java.lang.foreign.Arena arena = java.lang.foreign.Arena.ofConfined()) {
            MemorySegment spec = arena.allocate(SoulWorlds.WorldCreate.SIZE, 8);
            spec.set(java.lang.foreign.ValueLayout.JAVA_INT, SoulWorlds.WorldCreate.size, (int)
                    SoulWorlds.WorldCreate.SIZE);
            str(arena, spec, SoulWorlds.WorldCreate.name, keyed ? key : creator.name());
            spec.set(java.lang.foreign.ValueLayout.JAVA_INT, SoulWorlds.WorldCreate.environment, environment);
            str(arena, spec, SoulWorlds.WorldCreate.generator, generator);
            spec.set(java.lang.foreign.ValueLayout.JAVA_LONG, SoulWorlds.WorldCreate.seed, creator.seed());
            // As Paper: a plugin generator's Vanilla parts are those of the creator's world type
            int base = chunkGenerator == null
                    ? 0
                    : switch (creator.type()) {
                        case FLAT -> SoulWorlds.world_create_flag.FLAT_BASE;
                        case AMPLIFIED -> SoulWorlds.world_create_flag.AMPLIFIED_BASE;
                        case LARGE_BIOMES -> SoulWorlds.world_create_flag.LARGE_BIOMES_BASE;
                        default -> 0;
                    };
            spec.set(
                    java.lang.foreign.ValueLayout.JAVA_INT,
                    SoulWorlds.WorldCreate.flags,
                    SoulWorlds.world_create_flag.SEED
                            | base
                            | (creator.generateStructures() ? 0 : SoulWorlds.world_create_flag.NO_STRUCTURES));
            if (dimensionType != null) {
                str(arena, spec, SoulWorlds.WorldCreate.dimension_type, dimensionType);
            }
            // As Paper: a new world takes the generator's fixed spawn instead of searching one
            // (which generates chunks while the server waits)
            double[] spawn = chunkGenerator == null
                    ? null
                    : Generators.fixedSpawn(chunkGenerator, name, creator.environment(), creator.seed());
            if (spawn != null) {
                spec.set(
                        java.lang.foreign.ValueLayout.JAVA_DOUBLE,
                        SoulWorlds.WorldCreate.spawn + SoulCore.Vec3.x,
                        spawn[0]);
                spec.set(
                        java.lang.foreign.ValueLayout.JAVA_DOUBLE,
                        SoulWorlds.WorldCreate.spawn + SoulCore.Vec3.y,
                        spawn[1]);
                spec.set(
                        java.lang.foreign.ValueLayout.JAVA_DOUBLE,
                        SoulWorlds.WorldCreate.spawn + SoulCore.Vec3.z,
                        spawn[2]);
                spec.set(java.lang.foreign.ValueLayout.JAVA_FLOAT, SoulWorlds.WorldCreate.spawn_yaw, (float) spawn[3]);
                spec.set(
                        java.lang.foreign.ValueLayout.JAVA_INT,
                        SoulWorlds.WorldCreate.flags,
                        spec.get(java.lang.foreign.ValueLayout.JAVA_INT, SoulWorlds.WorldCreate.flags)
                                | SoulWorlds.world_create_flag.SPAWN);
            }
            MemorySegment out = arena.allocate(SoulCore.WorldHandle.SIZE, 8);
            CREATING.set(new Creating(creator, key, name, dimensionType));
            try {
                Ctx.check(openWorld(spec, out), "Server.createWorld");
            } finally {
                CREATING.remove();
            }
            id = Native.index(Native.handle(out, 0));
        }
        Api.refreshWorlds();
        VWorld world = world(id);
        boolean initialized = world != null && world.dimensionKey().equals(key);
        if (!initialized) {
            world = register(id, key, name, creator, dimensionType);
        }
        // As Paper: WorldInitEvent before the world's chunks, WorldLoadEvent once its spawn is ready.
        if (!initialized) {
            pluginManager.callEvent(new org.bukkit.event.world.WorldInitEvent(world));
        }
        Generators.created(world);
        pluginManager.callEvent(new org.bukkit.event.world.WorldLoadEvent(world));
        return world;
    }

    /**
     * The plugin and generator id bukkit.yml names for a world ({@code worlds.<name>.generator},
     * {@code Plugin[:id]}); null when it names none or no enabled plugin.
     */
    private Map.Entry<org.bukkit.plugin.Plugin, String> namedGenerator(String world) {
        String named = ConfigFiles.load(VServer.BUKKIT_YML).getString("worlds." + world + ".generator");
        if (named == null || named.isBlank()) {
            return null;
        }
        int colon = named.indexOf(':');
        org.bukkit.plugin.Plugin plugin = pluginManager.getPlugin(colon < 0 ? named : named.substring(0, colon));
        if (plugin == null || !plugin.isEnabled()) {
            getLogger()
                    .warning("World " + world + ": the generator " + named + " of bukkit.yml is not an enabled plugin");
            return null;
        }
        return new java.util.AbstractMap.SimpleImmutableEntry<>(plugin, colon < 0 ? null : named.substring(colon + 1));
    }

    /** CraftBukkit's {@code getGenerator(world)}: the chunk generator bukkit.yml names for a world; null when none. */
    protected final org.bukkit.generator.ChunkGenerator namedChunkGenerator(String world) {
        Map.Entry<org.bukkit.plugin.Plugin, String> named = namedGenerator(world);
        return named == null ? null : named.getKey().getDefaultWorldGenerator(world, named.getValue());
    }

    /** CraftBukkit's {@code getBiomeProvider(world)}: the biome provider of the generator bukkit.yml names; null when none. */
    protected final org.bukkit.generator.BiomeProvider namedBiomeProvider(String world) {
        Map.Entry<org.bukkit.plugin.Plugin, String> named = namedGenerator(world);
        return named == null ? null : named.getKey().getDefaultBiomeProvider(world, named.getValue());
    }

    /** The world {@link #createWorld} is creating on this thread. */
    private record Creating(org.bukkit.WorldCreator creator, String key, String name, String dimensionType) {}

    private static final ThreadLocal<Creating> CREATING = new ThreadLocal<>();

    /** The name of the world {@link #createWorld} is creating on this thread, if its key is {@code dimension}; null otherwise. */
    String creatingName(String dimension) {
        Creating c = CREATING.get();
        return c != null && c.key.equals(dimension) ? c.name : null;
    }

    /**
     * The server built the generator of a world (a plugin's): when it is the one {@link
     * #createWorld} is creating, the world becomes known and its {@code WorldInitEvent} fires
     * now, before its first chunk, as on Paper (Iris installs its generator then). Plugins run
     * while the server is inside the call that creates the world: without the callback's
     * context, whose call is still running.
     */
    void initCreated(String dimension) {
        Creating c = CREATING.get();
        if (c == null || !c.key.equals(dimension)) {
            return;
        }
        CREATING.remove();
        int id;
        try (java.lang.foreign.Arena arena = java.lang.foreign.Arena.ofConfined()) {
            MemorySegment name = arena.allocate(SoulCore.Str.SIZE, 8);
            str(arena, name, 0, dimension);
            MemorySegment out = arena.allocate(SoulCore.WorldHandle.SIZE, 8);
            if (SoulWorlds.find(Native.plugin, name, out) != SoulCore.status.OK) {
                return;
            }
            id = Native.index(Native.handle(out, 0));
        }
        VWorld world = register(id, c.key, c.name, c.creator, c.dimensionType);
        MemorySegment ctx = Ctx.current();
        Ctx.set(MemorySegment.NULL);
        try {
            pluginManager.callEvent(new org.bukkit.event.world.WorldInitEvent(world));
        } finally {
            Ctx.set(ctx);
        }
    }

    /** A {@code Str} record of {@code value} in {@code arena} at {@code offset} of {@code record}. */
    private static void str(java.lang.foreign.Arena arena, MemorySegment record, long offset, String value) {
        byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        MemorySegment data = arena.allocate(Math.max(1, bytes.length));
        MemorySegment.copy(bytes, 0, data, java.lang.foreign.ValueLayout.JAVA_BYTE, 0, bytes.length);
        record.set(java.lang.foreign.ValueLayout.ADDRESS, offset + SoulCore.Str.ptr, data);
        record.set(java.lang.foreign.ValueLayout.JAVA_LONG, offset + SoulCore.Str.len, bytes.length);
    }

    /** Makes a world {@link #createWorld} created known to the plugins. */
    private VWorld register(int id, String key, String name, org.bukkit.WorldCreator creator, String dimensionType) {
        try {
            VWorld world = (VWorld) VWorld.NEW.invokeExact(id, key, name);
            world.worldType = creator.type();
            world.structures = creator.generateStructures();
            if (dimensionType != null) {
                world.environment(creator.environment());
            }
            while (worlds.size() <= id) {
                worlds.add(null);
            }
            worlds.set(id, world);
            return world;
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /**
     * Opens a world at once on the main thread (the global owner may use it right away, as
     * Bukkit's createWorld returns a loaded world); elsewhere it loads at the start of the next
     * tick.
     */
    private static int openWorld(MemorySegment spec, MemorySegment out) {
        if (!Ctx.current().equals(MemorySegment.NULL)) {
            return SoulWorlds.open(Ctx.current(), spec, out);
        }
        return SoulWorlds.create(Native.plugin, spec, out);
    }

    @Override
    public org.bukkit.generator.ChunkGenerator.ChunkData createChunkData(World world) {
        return Generators.chunkData(world);
    }

    @Override
    public boolean unloadWorld(World world, boolean save) {
        if (!(world instanceof VWorld w) || world(w.id) != w) {
            return false;
        }
        Native.scratch();
        if (SoulWorlds.unload(Native.plugin, Api.world(w.id), save ? 1 : 0) != SoulCore.status.OK) {
            return false;
        }
        worlds.set(w.id, null);
        Api.refreshWorlds();
        return true;
    }

    @Override
    public boolean unloadWorld(String name, boolean save) {
        World world = getWorld(name);
        return world != null && unloadWorld(world, save);
    }

    @Override
    public World getWorld(String name) {
        for (VWorld w : worlds) {
            if (w != null
                    && (w.getName().equalsIgnoreCase(name) || w.dimensionKey().equals(name))) {
                return w;
            }
        }
        WorldNames.missed(name, worlds);
        return null;
    }

    @Override
    public World getWorld(UUID uid) {
        for (VWorld w : worlds) {
            if (w != null && w.getUID().equals(uid)) {
                return w;
            }
        }
        return null;
    }

    @Override
    public World getWorld(net.kyori.adventure.key.Key key) {
        for (VWorld w : worlds) {
            if (w != null && w.dimensionKey().equals(key.asString())) {
                return w;
            }
        }
        return null;
    }
}
