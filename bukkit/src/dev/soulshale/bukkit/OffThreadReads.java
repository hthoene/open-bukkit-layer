// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.bukkit.Location;

/**
 * Player positions for threads outside the layer's callbacks. Paper lets any thread read
 * {@code Player.getLocation} (Simple Voice Chat's UDP thread finds the listeners in range with
 * it); the server answers only on the world's owner. From the first such read of a player on,
 * the worlds refresh its published position on their owner every tick; nothing runs before.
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
