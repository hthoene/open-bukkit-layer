// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.plugin.Plugin;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.jvm.Native;
import org.openbukkit.nms.SyncListeners;

/** Asks the real ProtocolLib which packets have listeners on the server thread ({@link SyncListeners}). */
final class ProtocolLibListeners {
    private ProtocolLibListeners() {}

    private static final String PACKAGE = "com.comphenix.protocol.";
    private static Plugin asked;

    static void enabled(Plugin plugin) {
        if (!plugin.getName().equals("ProtocolLib") || !NmsMode.attached()) {
            return;
        }
        try {
            ClassLoader loader = plugin.getClass().getClassLoader();
            Object manager = Class.forName(PACKAGE + "ProtocolLibrary", true, loader)
                    .getMethod("getProtocolManager")
                    .invoke(null);
            Class<?> listeners = Class.forName(PACKAGE + "injector.ListenerManager", true, loader);
            if (!listeners.isInstance(manager) || !ServerThreadCalls.ready()) {
                return;
            }
            Method listened =
                    listeners.getMethod("hasMainThreadListener", Class.forName(PACKAGE + "PacketType", true, loader));
            Class<?> protocol = Class.forName(PACKAGE + "PacketType$Protocol", true, loader);
            Method typeOf = Class.forName(PACKAGE + "injector.packet.PacketRegistry", true, loader)
                    .getMethod("getPacketType", protocol, Class.class);
            Object play = protocol.getField("PLAY").get(null);
            Object configuration = protocol.getField("CONFIGURATION").get(null);
            Map<Class<?>, Optional<Object>> played = new ConcurrentHashMap<>();
            Map<Class<?>, Optional<Object>> configured = new ConcurrentHashMap<>();
            asked = plugin;
            SyncListeners.set((inPlay, packet) -> {
                Object type = (inPlay ? played : configured)
                        .computeIfAbsent(
                                packet, p -> Optional.ofNullable(call(typeOf, null, inPlay ? play : configuration, p)))
                        .orElse(null);
                return type != null && Boolean.TRUE.equals(call(listened, manager, type));
            });
        } catch (ReflectiveOperationException | LinkageError e) {
            Native.log(SoulCore.LOG_LEVEL_DEBUG, "ProtocolLib does not tell its server thread listeners: " + e);
        }
    }

    private static Object call(Method method, Object on, Object... arguments) {
        try {
            return method.invoke(on, arguments);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    static void disabled(Plugin plugin) {
        if (plugin == asked) {
            asked = null;
            SyncListeners.set(null);
        }
    }
}
