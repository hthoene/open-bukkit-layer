// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.RegisteredListener;
import org.openbukkit.abi.SoulCore;

/** What other plugins of the server decide between the layer's stages stays. */
final class SelfTestForeign {
    private SelfTestForeign() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    static void run() throws Exception {
        var plugin = (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTestForeign.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, m, a) -> switch (m.getName()) {
                    case "getName" -> "Test";
                    case "isEnabled" -> true;
                    default -> null;
                });
        List<Boolean> seen = new ArrayList<>();
        boolean[] allow = {false};
        var handlers = SelfTestInTurn.First.getHandlerList();
        var listener = new RegisteredListener(
                new org.bukkit.event.Listener() {},
                (l, e) -> {
                    var first = (SelfTestInTurn.First) e;
                    seen.add(first.isCancelled());
                    if (allow[0]) first.setCancelled(false);
                },
                EventPriority.MONITOR,
                plugin,
                false);
        handlers.register(listener);
        long at = SoulCore.EventHeader.cancelled;
        var header = Arena.ofAuto().allocate(SoulCore.EventHeader.SIZE);
        var fire = EventStates.Fire.of(header, new SelfTestInTurn.First());
        fire.run(EventPriority.LOWEST);
        // another plugin of the server cancels it between two stages
        header.set(JAVA_INT, at, 1);
        fire.run(EventPriority.HIGH);
        fire.run(EventPriority.HIGHEST);
        check(header.get(JAVA_INT, at) == 1, "a stage without a change keeps another plugin's cancelling");
        fire.run(EventPriority.MONITOR);
        check(seen.equals(List.of(true)), "listeners see it: " + seen);
        handlers.unregister(listener);
        // one that takes it back by its own call still does
        allow[0] = true;
        handlers.register(new RegisteredListener(
                new org.bukkit.event.Listener() {},
                (l, e) -> {
                    ((SelfTestInTurn.First) e).setCancelled(false);
                },
                EventPriority.HIGH,
                plugin,
                false));
        header.set(JAVA_INT, at, 0);
        fire = EventStates.Fire.of(header, new SelfTestInTurn.First());
        fire.run(EventPriority.LOWEST);
        header.set(JAVA_INT, at, 1);
        fire.run(EventPriority.HIGH);
        check(header.get(JAVA_INT, at) == 0, "a listener's own call decides after it");
        for (RegisteredListener l : handlers.getRegisteredListeners()) handlers.unregister(l);

        var flags = Arena.ofAuto().allocate(3);
        flags.fill((byte) 1);
        flags.asSlice(0, 1).fill((byte) 0);
        boolean[] cleared = new boolean[3];
        Events.State.keep(flags, 0, true, cleared);
        Events.State.keep(flags, 1, false, cleared);
        Events.State.keep(flags, 2, false, cleared);
        Events.State.keep(flags, 2, true, cleared);
        check(
                java.util.Arrays.equals(flags.toArray(JAVA_BYTE), new byte[] {0, 0, 1}),
                "a block another plugin keeps stays, one a listener took out and put back goes");
    }
}
