// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.behave;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Pig;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What plugins find and may do in the events of a chunk that loads and unloads, in an empty world
 * of its own: {@code chunkevents start} fills three chunks, {@code unload} lets them go, {@code
 * load} gets them back (each with a save in its load event), {@code flush} too with a save that waits for the disk, {@code raise <x>} makes a chunk that
 * is only a neighbour's border full and reads it at once, {@code moved} has a pig load one in its
 * own tick, {@code said} answers what was seen since the last answer, {@code reopen} saves and drops the world and opens
 * it from its files, {@code open} does that after a restart, {@code end} drops the world.
 */
final class ChunkEvents implements Listener {
    private static final int[] CHUNKS = {10, 20, 30};
    private static ChunkEvents active;

    private final JavaPlugin plugin = JavaPlugin.getPlugin(BehavePlugin.class);
    private final NamespacedKey key = new NamespacedKey(plugin, "chunkevents");
    private final World world;
    private final Map<String, List<Object>> seen = new TreeMap<>();
    private boolean saves;
    private boolean flush;
    private boolean moved;

    private ChunkEvents(World world) {
        this.world = world;
    }

    static Object run(String[] a) {
        if (a[0].equals("start") || a[0].equals("open")) {
            open();
            if (a[0].equals("start")) active.fill();
            return "ok";
        }
        ChunkEvents now = active;
        switch (a[0]) {
            case "unload" -> now.world.removePluginChunkTickets(now.plugin);
            case "load" -> now.load(false);
            case "flush" -> now.load(true);
            case "raise" -> now.raise(Integer.parseInt(a[1]));
            case "moved" -> now.moved = true;
            case "reopen" -> {
                now.close(true);
                open();
            }
            case "end" -> now.close(false);
            default -> {
                Map<String, Object> out = new TreeMap<>(now.seen);
                now.seen.clear();
                BehavePlugin.INSTANCE.recorder.take();
                return Map.of("call", "chunkevents " + String.join(" ", a), "args", List.of(), "r", out);
            }
        }
        return "ok";
    }

    private static void open() {
        active = new ChunkEvents(
                Bukkit.createWorld(new WorldCreator("bh_chunkevents").generator(new ChunkGenerator() {})));
        Bukkit.getPluginManager().registerEvents(active, active.plugin);
    }

    private void close(boolean save) {
        HandlerList.unregisterAll(this);
        world.removePluginChunkTickets(plugin);
        if (!Bukkit.unloadWorld(world, save)) throw new IllegalStateException("the world stayed");
        active = null;
    }

    private void fill() {
        for (int x : CHUNKS) {
            world.addPluginChunkTicket(x, 0, plugin);
            world.getChunkAt(x, 0);
            for (String name : List.of("a", "b", "c")) {
                world.spawn(new Location(world, x * 16 + 8.5, 100, name.charAt(0) - 'a' + 4.5), ArmorStand.class, s -> {
                    s.setGravity(false);
                    s.setCustomName(name);
                });
            }
        }
    }

    private void load(boolean flush) {
        saves = true;
        this.flush = flush;
        for (int x : CHUNKS) {
            world.addPluginChunkTicket(x, 0, plugin);
            Chunk chunk = world.getChunkAt(x, 0);
            note(x, "after getChunkAt " + names(Arrays.asList(chunk.getEntities())));
        }
        saves = false;
    }

    private void raise(int x) {
        note(x, "loaded before " + world.isChunkLoaded(x, 0));
        world.addPluginChunkTicket(x, 0, plugin);
        Chunk chunk = world.getChunkAt(x, 0);
        note(x, "raised " + names(Arrays.asList(chunk.getEntities())) + " " + chunk.isEntitiesLoaded());
    }

    private void note(int x, Object what) {
        seen.computeIfAbsent("chunk " + x, k -> new ArrayList<>()).add(what);
    }

    /** Their names, with a + for what a listener wrote into the data on the way out. */
    private String names(Collection<? extends Entity> entities) {
        return entities.stream()
                .map(e -> name(e) + (e.getPersistentDataContainer().has(key) ? "+" : ""))
                .sorted()
                .toList()
                .toString();
    }

    /** What the chunk, the world and the server know of the chunk in its event. */
    private String state(Chunk c) {
        return "chunk " + names(Arrays.asList(c.getEntities()))
                + " loaded " + c.isLoaded() + " " + world.isChunkLoaded(c.getX(), c.getZ()) + " " + c.isEntitiesLoaded()
                + " world "
                + names(world.getEntities().stream()
                        .filter(e -> e.getLocation().getBlockX() >> 4 == c.getX())
                        .toList())
                + " near "
                + names(world.getNearbyEntities(new Location(world, c.getX() * 16 + 8, 100, 8), 8, 8, 8));
    }

    private static String name(Entity e) {
        return e.getCustomName() == null ? e.getType().name() : e.getCustomName();
    }

    private static String state(Entity e) {
        return name(e) + " valid " + e.isValid() + " dead " + e.isDead() + " in world " + e.isInWorld() + " found "
                + (Bukkit.getEntity(e.getUniqueId()) != null) + " at "
                + e.getLocation().getBlockX();
    }

    @EventHandler
    void on(ChunkLoadEvent e) {
        if (e.getWorld() != world || e.getChunk().getZ() != 0) return;
        int x = e.getChunk().getX();
        if (x % 10 != 0) return;
        note(x, "ChunkLoad new " + e.isNewChunk() + " " + state(e.getChunk()));
        if (!saves) return;
        try {
            world.save(flush);
            note(x, "saved");
        } catch (RuntimeException t) {
            note(x, "refused " + t.getClass().getSimpleName());
        }
    }

    @EventHandler
    void on(EntitiesLoadEvent e) {
        if (e.getWorld() == world && !e.getEntities().isEmpty()) {
            note(e.getChunk().getX(), "EntitiesLoad " + names(e.getEntities()) + " " + state(e.getChunk()));
        }
    }

    @EventHandler
    void on(EntitiesUnloadEvent e) {
        if (e.getWorld() != world || e.getEntities().isEmpty()) return;
        int x = e.getChunk().getX();
        note(x, "EntitiesUnload " + names(e.getEntities()) + " " + state(e.getChunk()));
        for (Entity entity : e.getEntities().stream()
                .sorted(java.util.Comparator.comparing(ChunkEvents::name))
                .toList()) {
            note(x, state(entity));
            // What a listener writes on the way out is what comes back.
            if (x == 20) {
                if (name(entity).equals("a")) entity.remove();
                if (name(entity).equals("b")) entity.setCustomName("b2");
                if (name(entity).equals("c"))
                    entity.getPersistentDataContainer().set(key, PersistentDataType.STRING, "kept");
                note(x, "then " + state(entity));
            }
        }
    }

    @EventHandler
    void on(ChunkUnloadEvent e) {
        int x = e.getChunk().getX();
        if (e.getWorld() == world && e.getChunk().getZ() == 0 && x % 10 == 0) {
            note(x, "ChunkUnload " + state(e.getChunk()));
        }
    }

    @EventHandler
    void on(WorldSaveEvent e) {
        // One save here may answer all that were asked for in one tick.
        if (e.getWorld() == world) seen.put("saves", List.of("WorldSave"));
    }

    /** A chunk that loads in the middle of a pig's own tick. */
    @EventHandler
    void on(io.papermc.paper.event.entity.EntityMoveEvent e) {
        if (!moved || !(e.getEntity() instanceof Pig)) return;
        moved = false;
        try {
            Chunk chunk = world.getChunkAt(30, 0);
            note(30, "in a tick " + names(Arrays.asList(chunk.getEntities())) + " " + chunk.isEntitiesLoaded());
        } catch (RuntimeException t) {
            note(30, "refused " + t.getClass().getSimpleName());
        }
    }
}
