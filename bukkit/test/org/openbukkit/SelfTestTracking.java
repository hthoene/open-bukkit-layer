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
 * the spawn (its UUID, type and the receiver's world), never looked up in the world (that read
 * was refused hundreds of times a minute). Here without a server, where every host call fails. A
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

    private static byte[] spawn(int networkId, UUID id, int type) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        varInt(out, 1);
        varInt(out, networkId);
        for (long half : new long[] {id.getMostSignificantBits(), id.getLeastSignificantBits()}) {
            for (int i = 56; i >= 0; i -= 8) {
                out.write((int) (half >>> i));
            }
        }
        varInt(out, type);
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

    /** Runs {@code body} on a thread outside any callback, as the network threads call. */
    private static void onNetworkThread(Runnable body) throws InterruptedException {
        Throwable[] failed = new Throwable[1];
        Thread t = new Thread(
                () -> {
                    try {
                        body.run();
                    } catch (Throwable e) {
                        failed[0] = e;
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
            PlayerTrackEntityEvent.getHandlerList().unregister(track);
            PlayerUntrackEntityEvent.getHandlerList().unregister(untrack);
        }
    }
}
