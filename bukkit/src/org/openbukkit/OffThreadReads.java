// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.bukkit.Location;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulPlayers;
import org.openbukkit.jvm.Native;

/**
 * Player positions for threads outside the layer's callbacks. Paper lets any thread read
 * {@code Player.getLocation} (Simple Voice Chat's UDP thread finds the listeners in range with
 * it). A server with {@code players.position} answers it on any thread from the position each
 * world publishes per tick. On an older one only the world's owner answers: from the first such
 * read of a player on, the worlds refresh its published position on their owner every tick.
 */
final class OffThreadReads {
    /** How long the first read of a player waits for its world's tick. */
    private static final long FIRST_WAIT_MS = 100;

    private static final Set<VPlayer> READ = ConcurrentHashMap.newKeySet();
    /** The worlds (ids) with a refresh task. */
    private static final Set<Integer> WORLDS = ConcurrentHashMap.newKeySet();

    private OffThreadReads() {}

    /**
     * The player's position for a thread outside the callbacks, into {@code into}: the one its
     * world published in its last tick. The first read waits for that tick, at most
     * {@link #FIRST_WAIT_MS} (the reader may hold up the world, e.g. a callback joining it). False
     * when there is none yet: the caller answers from its cache.
     */
    static boolean location(VPlayer player, Location into) {
        if (PUBLISHED) {
            return published(player, into);
        }
        Location at = ((VEntity) player).published;
        if (at == null) {
            track(player);
            CompletableFuture<Location> first = new CompletableFuture<>();
            Layer.server.scheduler.onWorld(player.worldId(), () -> {
                try {
                    first.complete(player.getLocation());
                } catch (RuntimeException e) {
                    first.complete(null);
                }
            });
            try {
                at = first.get(FIRST_WAIT_MS, TimeUnit.MILLISECONDS);
            } catch (ExecutionException | TimeoutException e) {
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            if (at == null) {
                return false;
            }
        }
        into.setWorld(at.getWorld());
        into.set(at.getX(), at.getY(), at.getZ());
        into.setYaw(at.getYaw());
        into.setPitch(at.getPitch());
        return true;
    }

    /**
     * Whether the server answers {@code players.position} (ABI 1.9) from the position each world
     * publishes per tick, on any thread: then no world runs a refresh task for the reads.
     */
    private static final boolean PUBLISHED =
            !Native.table(SoulPlayers.NAME, SoulPlayers.MAJOR, 9).equals(MemorySegment.NULL);

    /** The player's position its world published in its last tick; false while it is in no world. */
    private static boolean published(VPlayer player, Location into) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulPlayers.PlayerPosition.SIZE);
        out.set(JAVA_INT, SoulPlayers.PlayerPosition.size, (int) SoulPlayers.PlayerPosition.SIZE);
        if (SoulPlayers.position(Native.plugin, s.uuid(player.getUniqueId()), out) != SoulCore.status.OK) {
            return false;
        }
        VWorld world = Layer.server.world(EntityApi.worldIndex(out, SoulPlayers.PlayerPosition.world));
        if (world == null) {
            return false;
        }
        into.setWorld(world);
        into.set(
                out.get(JAVA_DOUBLE, SoulPlayers.PlayerPosition.pos + SoulCore.Vec3.x),
                out.get(JAVA_DOUBLE, SoulPlayers.PlayerPosition.pos + SoulCore.Vec3.y),
                out.get(JAVA_DOUBLE, SoulPlayers.PlayerPosition.pos + SoulCore.Vec3.z));
        into.setYaw(out.get(JAVA_FLOAT, SoulPlayers.PlayerPosition.yaw));
        into.setPitch(out.get(JAVA_FLOAT, SoulPlayers.PlayerPosition.pitch));
        return true;
    }

    /** A thread outside the callbacks reads the player's position: its worlds publish it every tick. */
    static void track(VPlayer player) {
        if (READ.add(player)) {
            ((VEntity) player).readElsewhere = true;
            refreshIn(((VEntity) player).world);
        }
    }

    /** The player left the server. */
    static void forget(VPlayer player) {
        READ.remove(player);
        VEntity entity = player;
        entity.readElsewhere = false;
        entity.published = null;
    }

    private static void refreshIn(VWorld world) {
        if (world != null && WORLDS.add(world.id)) {
            int id = world.id;
            Layer.server.scheduler.sync(null, () -> refresh(id), 0, 1, id);
        }
    }

    /** Every tick on the owner of world {@code id}: the read players in it publish where they are. */
    private static void refresh(int id) {
        for (VPlayer player : READ) {
            int now = player.worldId();
            if (now == id) {
                player.getLocation();
            } else {
                refreshIn(Layer.server.world(now));
            }
        }
    }
}
