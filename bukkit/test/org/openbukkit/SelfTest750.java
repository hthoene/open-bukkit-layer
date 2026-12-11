// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.destroystokyo.paper.event.player.PlayerHandshakeEvent;
import io.papermc.paper.event.player.AsyncChatCommandDecorateEvent;
import java.util.concurrent.atomic.AtomicReference;
import net.kyori.adventure.text.Component;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;

/**
 * #750: Paper's {@code PlayerHandshakeEvent} of a login and {@code AsyncChatCommandDecorateEvent} of the
 * console's chat commands, as the layer fires them.
 */
final class SelfTest750 {
    private SelfTest750() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    static void run() {
        handshake();
        decorate();
    }

    private static org.bukkit.plugin.Plugin plugin() {
        return (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest750.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, method, a) -> switch (method.getName()) {
                    case "isEnabled" -> true;
                    case "getName" -> "SelfTest750";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == a[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Listener listen(Class<? extends Event> type, EventExecutor executor) {
        Listener listener = new Listener() {};
        Layer.server.pluginManager.registerEvent(type, listener, EventPriority.NORMAL, executor, plugin());
        return listener;
    }

    /** The handshake's host goes without its port; a failed handshake refuses the login with its message. */
    private static void handshake() {
        AtomicReference<PlayerHandshakeEvent> seen = new AtomicReference<>();
        Listener listener = listen(PlayerHandshakeEvent.class, (l, ev) -> {
            PlayerHandshakeEvent hs = (PlayerHandshakeEvent) ev;
            seen.set(hs);
            if (hs.getOriginalHandshake().startsWith("fail.")) {
                hs.setCancelled(false);
                hs.setFailed(true);
                hs.failMessage(Component.text("no"));
            }
        });
        try {
            check(PreLogin.handshake("127.0.0.1", "play.example:25565") == null, "handshake: a cancelled one goes on");
            PlayerHandshakeEvent hs = seen.get();
            check(hs != null && hs.getOriginalHandshake().equals("play.example"), "handshake: host without port");
            check("127.0.0.1".equals(hs.getOriginalSocketAddressHostname()), "handshake: the socket's address");
            check(hs.isCancelled(), "handshake: cancelled by default (the server's own handshake)");
            check(
                    Component.text("no").equals(PreLogin.handshake("127.0.0.1", "fail.example:25565")),
                    "handshake: a failed one refuses with its message");
        } finally {
            HandlerList.unregisterAll(listener);
        }
    }

    /** The console's say/msg get the decorated message; other commands and unchanged messages stay. */
    private static void decorate() {
        AtomicReference<AsyncChatCommandDecorateEvent> seen = new AtomicReference<>();
        Listener listener = listen(AsyncChatCommandDecorateEvent.class, (l, ev) -> {
            AsyncChatCommandDecorateEvent d = (AsyncChatCommandDecorateEvent) ev;
            seen.set(d);
            if (d.originalMessage().equals(Component.text("hi"))) {
                d.result(Component.text("hello"));
            }
        });
        try {
            check("say hello".equals(Events.decorateCommand(null, "say hi")), "decorate: console say");
            check(seen.get() != null && seen.get().player() == null, "decorate: the console has no player");
            check(
                    "msg Steve hello".equals(Events.decorateCommand(null, "msg Steve hi")),
                    "decorate: msg keeps its target");
            check(Events.decorateCommand(null, "say other") == null, "decorate: an unchanged message stays");
            seen.set(null);
            check(
                    Events.decorateCommand(null, "time set day") == null && seen.get() == null,
                    "decorate: only chat commands");
        } finally {
            HandlerList.unregisterAll(listener);
        }
    }
}
