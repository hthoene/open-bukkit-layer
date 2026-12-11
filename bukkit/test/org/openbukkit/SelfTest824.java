// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.RegisteredListener;

/**
 * #824: the round trip of {@code reenterConfiguration}: the client's acknowledgement of the
 * player sent back fires Paper's {@code PlayerConnectionReconfigureEvent} once, with the
 * connection's number, and {@code completeReconfiguration} on that connection releases the
 * layer's hold (here without a server: it changes nothing and may be called again). An
 * acknowledgement nobody asked for fires nothing.
 */
final class SelfTest824 {
    private SelfTest824() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    static void run() {
        var plugin = (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest824.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, m, a) -> switch (m.getName()) {
                    case "getName" -> "Test";
                    case "isEnabled" -> true;
                    default -> null;
                });
        List<VConfigConnection> seen = new ArrayList<>();
        var handlers = PlayerConnectionReconfigureEvent.getHandlerList();
        var listener = new RegisteredListener(
                new org.bukkit.event.Listener() {},
                (l, event) -> seen.add((VConfigConnection) ((PlayerConnectionReconfigureEvent) event).getConnection()),
                EventPriority.NORMAL,
                plugin,
                false);
        handlers.register(listener);
        boolean listened = ServerPackets.reconfigureListened;
        ServerPackets.reconfigureListened = true;
        try {
            UUID uuid = UUID.randomUUID();
            byte[] ack = {0x0F};
            ServerPackets.reconfigured(42, uuid, "127.0.0.1:25565", ack);
            check(seen.isEmpty(), "an acknowledgement nobody asked for fires no reconfigure event");
            check(ServerPackets.reconfiguring(uuid, "Steve"), "reenterConfiguration records the player");
            check(!ServerPackets.reconfiguring(uuid, "Steve"), "a second reenterConfiguration is the same request");
            check(
                    ServerPackets.reconfigured(42, uuid, "127.0.0.1:25565", ack) == null && seen.size() == 1,
                    "the acknowledgement fires PlayerConnectionReconfigureEvent once");
            VConfigConnection c = seen.getFirst();
            check(
                    c.reconfiguring == 42
                            && "Steve".equals(c.getProfile().getName())
                            && uuid.equals(c.getProfile().getId())
                            && c.isConnected(),
                    "the event's connection is the player's, with its connection number");
            c.completeReconfiguration();
            c.completeReconfiguration();
            ServerPackets.reconfigured(42, uuid, "127.0.0.1:25565", ack);
            check(seen.size() == 1, "a later acknowledgement fires nothing more");
            ServerPackets.reconfiguring(uuid, "Steve");
            ServerPackets.reconfigureFailed(uuid);
            ServerPackets.reconfigured(42, uuid, "127.0.0.1:25565", ack);
            check(seen.size() == 1, "a refused reconfigure is forgotten");
            var login = new VConfigConnection(c.getProfile(), java.net.InetAddress.getLoopbackAddress());
            try {
                login.completeReconfiguration();
                check(false, "completeReconfiguration at the login refuses");
            } catch (UnsupportedOperationException expected) {
                // not being reconfigured
            }
        } finally {
            ServerPackets.reconfigureListened = listened;
            handlers.unregister(listener);
        }
    }
}
