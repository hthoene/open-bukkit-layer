// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Pig;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredListener;

/**
 * Paper's {@code PlayerTrackEntityEvent} and {@code PlayerUntrackEntityEvent} come from the spawn
 * and removal packets on a network thread, whose context owns no world: the entity is made from
 * the spawn (its UUID, type, id, position and the receiver's world), never looked up in the world
 * (that read was refused hundreds of times a minute). Here without a server, where every host call fails. A
 * spawn a plugin sent fires nothing, as on Paper.
 */
final class SelfTestTracking {
    private SelfTestTracking() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private static void varInt(ByteArrayOutputStream out, int value) {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    private static void u64(ByteArrayOutputStream out, long value) {
        for (int i = 56; i >= 0; i -= 8) {
            out.write((int) (value >>> i));
        }
    }

    /** An {@code add_entity} body at (1.5, 64, -2.25), moving (a packed velocity with its extra scale), pitch -45, yaw 90. */
    private static byte[] spawn(int networkId, UUID id, int type) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        varInt(out, 1);
        varInt(out, networkId);
        u64(out, id.getMostSignificantBits());
        u64(out, id.getLeastSignificantBits());
        varInt(out, type);
        for (double d : new double[] {1.5, 64, -2.25}) {
            u64(out, Double.doubleToLongBits(d));
        }
        out.writeBytes(new byte[] {7, 1, 2, 3, 4, 5});
        varInt(out, 300);
        out.write(-32);
        out.write(64);
        out.write(64);
        varInt(out, 0);
        return out.toByteArray();
    }

    private static RegisteredListener listen(HandlerList handlers, List<Event> seen) {
        var plugin = (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTestTracking.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, m, a) -> switch (m.getName()) {
                    case "getName" -> "Test";
                    case "isEnabled" -> true;
                    default -> null;
                });
        var listener = new RegisteredListener(
                new org.bukkit.event.Listener() {}, (l, event) -> seen.add(event), EventPriority.NORMAL, plugin, false);
        handlers.register(listener);
        return listener;
    }

    /**
     * Runs {@code body} on a thread in a packet listener's callback whose context owns no world,
     * as the network threads call.
     */
    private static void onNetworkThread(Runnable body) throws InterruptedException {
        Throwable[] failed = new Throwable[1];
        Thread owner = org.openbukkit.jvm.Native.owner;
        Thread t = new Thread(
                () -> {
                    Ctx.set(java.lang.foreign.MemorySegment.ofAddress(1));
                    org.openbukkit.jvm.Native.epoch++;
                    try {
                        body.run();
                    } catch (Throwable e) {
                        failed[0] = e;
                    } finally {
                        Ctx.set(java.lang.foreign.MemorySegment.NULL);
                        org.openbukkit.jvm.Native.epoch++;
                        org.openbukkit.jvm.Native.owner = owner;
                    }
                },
                "soulshale-net");
        t.start();
        t.join();
        check(failed[0] == null, "tracking events off the world's thread: " + failed[0]);
    }

    static void run(VWorld world) throws InterruptedException {
        VPlayer player = VPlayer.create(world, UUID.randomUUID(), "Steve");
        List<Event> seen = new ArrayList<>();
        var track = listen(PlayerTrackEntityEvent.getHandlerList(), seen);
        var untrack = listen(PlayerUntrackEntityEvent.getHandlerList(), seen);
        // Emotecraft's listener: getHandle() reads the entity's position and id.
        List<Object> read = new ArrayList<>();
        var reader = new RegisteredListener(
                new org.bukkit.event.Listener() {},
                (l, event) -> {
                    if (event instanceof PlayerTrackEntityEvent t) {
                        read.add(t.getEntity().getLocation());
                        read.add(t.getEntity().getEntityId());
                    }
                },
                EventPriority.NORMAL,
                track.getPlugin(),
                false);
        PlayerTrackEntityEvent.getHandlerList().register(reader);
        VPlayer other = VPlayer.create(world, UUID.randomUUID(), "Alex");
        boolean recorded = ServerPackets.recordTracked;
        int addEntity = ServerPackets.addEntityId;
        ServerPackets.recordTracked = true;
        ServerPackets.addEntityId = 1;
        VMenuViews.REGISTRY_IDS.put("minecraft:entity_type", List.of("minecraft:allay", "minecraft:pig"));
        try {
            UUID pig = UUID.randomUUID();
            onNetworkThread(() -> check(ServerPackets.track(player, world, spawn(7, pig, 1)) == null, "spawn sent"));
            check(seen.size() == 1 && seen.getFirst() instanceof PlayerTrackEntityEvent, "the spawn fires the event");
            Entity entity = ((PlayerTrackEntityEvent) seen.getFirst()).getEntity();
            check(
                    ((PlayerTrackEntityEvent) seen.getFirst()).getPlayer() == player
                            && entity instanceof Pig
                            && entity.getType() == EntityType.PIG
                            && pig.equals(entity.getUniqueId())
                            && entity.getWorld() == world,
                    "the tracked entity is the spawned pig in the receiver's world");
            check(
                    read.size() == 2
                            && read.get(0).equals(new org.bukkit.Location(world, 1.5, 64, -2.25, 90, -45))
                            && read.get(1).equals(7),
                    "the listener reads where the spawn shows the entity and its id: " + read);
            // Emotecraft asks who sees a player from its Netty decoder (#1853): the spawns answer.
            Layer.server.players.put(player.getUniqueId(), player);
            Layer.server.players.put(other.getUniqueId(), other);
            onNetworkThread(() -> ServerPackets.track(other, world, spawn(9, pig, 1)));
            onNetworkThread(() -> ServerPackets.track(other, world, spawn(10, player.getUniqueId(), 1)));
            // Entity.getTrackedBy's answer where the server refuses the read (no server here).
            java.util.Set<?>[] trackedBy = new java.util.Set<?>[2];
            onNetworkThread(() -> {
                trackedBy[0] = ServerPackets.trackedBy(pig, entity);
                trackedBy[1] = ServerPackets.trackedBy(player.getUniqueId(), player);
            });
            check(trackedBy[0].equals(java.util.Set.of(player, other)), "the pig is tracked by: " + trackedBy[0]);
            check(trackedBy[1].equals(java.util.Set.of(other)), "the player is tracked by: " + trackedBy[1]);
            ByteArrayOutputStream gone = new ByteArrayOutputStream();
            varInt(gone, 2);
            varInt(gone, 1);
            varInt(gone, 10);
            onNetworkThread(() -> ServerPackets.untrack(other, gone.toByteArray()));
            check(ServerPackets.trackedBy(player.getUniqueId(), player).isEmpty(), "the removal ends the tracking");
            seen.subList(1, seen.size()).clear();
            ServerPackets.cleared(0, other.getUniqueId(), "", new byte[] {3});
            check(
                    ServerPackets.trackedBy(pig, null).equals(java.util.Set.of(player)),
                    "a respawn forgets what the client was sent");
            Layer.server.players.remove(player.getUniqueId());
            check(ServerPackets.trackedBy(pig, null).isEmpty(), "only online players track");
            Layer.server.players.put(player.getUniqueId(), player);
            ByteArrayOutputStream removal = new ByteArrayOutputStream();
            varInt(removal, 2);
            varInt(removal, 1);
            varInt(removal, 7);
            onNetworkThread(() -> ServerPackets.untrack(player, removal.toByteArray()));
            check(
                    seen.size() == 2
                            && seen.get(1) instanceof PlayerUntrackEntityEvent u
                            && u.getEntity() == entity
                            && u.getPlayer() == player,
                    "the removal untracks the same entity");
            UUID hologram = UUID.randomUUID();
            byte[] fake = spawn(8, hologram, 1);
            ServerPackets.pluginSends(player.getUniqueId(), fake, 0);
            onNetworkThread(() -> ServerPackets.track(player, world, fake));
            check(seen.size() == 2, "a spawn a plugin sent fires no PlayerTrackEntityEvent");
            onNetworkThread(() -> ServerPackets.track(player, world, fake));
            check(seen.size() == 3, "only the plugin's spawn is skipped, once");
        } finally {
            VMenuViews.REGISTRY_IDS.remove("minecraft:entity_type");
            ServerPackets.recordTracked = recorded;
            ServerPackets.addEntityId = addEntity;
            ServerPackets.forget(player.getUniqueId());
            ServerPackets.forget(other.getUniqueId());
            Layer.server.players.remove(player.getUniqueId());
            Layer.server.players.remove(other.getUniqueId());
            PlayerTrackEntityEvent.getHandlerList().unregister(track);
            PlayerTrackEntityEvent.getHandlerList().unregister(reader);
            PlayerUntrackEntityEvent.getHandlerList().unregister(untrack);
        }
    }
}
