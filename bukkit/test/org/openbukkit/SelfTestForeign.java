// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.EventPriority;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.RegisteredListener;
import org.openbukkit.abi.SoulCore;

/** What other plugins of the server decide between the layer's stages stays, and the permissions file. */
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

        var file = Files.createTempFile("permissions", ".yml");
        var pm = Layer.server.pluginManager;
        try {
            Files.writeString(file, """
                selftest.use:
                  default: false
                  description: from the file
                  children:
                    selftest.use.more: true
                selftest.plain: {}
                """);
            CustomPermissions.load(file.toFile(), Layer.server.getLogger());
            Permission use = pm.getPermission("selftest.use");
            check(
                    use != null
                            && use.getDefault() == PermissionDefault.FALSE
                            && use.getChildren().get("selftest.use.more")
                            && pm.getPermission("selftest.plain").getDefault() == PermissionDefault.OP,
                    "the permissions file defines permissions: " + use);
            Files.writeString(file, "a: [");
            CustomPermissions.load(file.toFile(), Layer.server.getLogger());
            Files.writeString(file, "");
            CustomPermissions.load(file.toFile(), Layer.server.getLogger());
        } finally {
            Files.delete(file);
            pm.removePermission("selftest.use");
            pm.removePermission("selftest.plain");
        }
    }

    /** Lengths, sizes and nesting of a client's NBT beyond Vanilla's limits are refused. */
    static void nbt() {
        byte[] huge = {7, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff};
        byte[] list = {9, 1, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff};
        byte[] typeless = {9, 0, 0, 0, 0, 1, 0};
        for (byte[] bad : List.of(huge, list, typeless)) {
            check(
                    SelfTest.refuses(() -> BinaryNbt.readNetwork(bad, 32768, 16), RuntimeException.class),
                    "NBT length refused");
        }
        Object nested = 1;
        for (int i = 0; i < 16; i++) nested = List.of(nested);
        byte[] deep = BinaryNbt.writeNetwork(nested);
        byte[] deeper = BinaryNbt.writeNetwork(List.of(nested));
        check(
                BinaryNbt.readNetwork(deep, 32768, 16) != null
                        && SelfTest.refuses(() -> BinaryNbt.readNetwork(deeper, 32768, 16), RuntimeException.class),
                "16 levels are read, 17 are not");
        byte[] fits = BinaryNbt.writeNetwork(new byte[32768 - 24]);
        byte[] big = BinaryNbt.writeNetwork(new byte[32768 - 23]);
        check(
                BinaryNbt.readNetwork(fits, 32768, 16) != null
                        && SelfTest.refuses(() -> BinaryNbt.readNetwork(big, 32768, 16), RuntimeException.class),
                "32768 bytes as Vanilla counts them");
    }
}
