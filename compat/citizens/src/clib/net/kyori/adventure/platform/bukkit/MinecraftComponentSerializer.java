// SPDX-License-Identifier: GPL-3.0-only
package clib.net.kyori.adventure.platform.bukkit;

import clib.net.kyori.adventure.text.Component;

/**
 * Soulshale's stand-in for Adventure's Minecraft component serializer in Citizens (Adventure's
 * own one needs Minecraft's internals and fails without NMS mode): a "Minecraft component" is
 * the Adventure component itself, which the bridge ({@code NMSImpl.sendComponent}) turns into the
 * server's text. Citizens loads Adventure's Bukkit platform under this relocated name; this class
 * comes first in its class path. Written for Soulshale; no code of Adventure.
 */
public final class MinecraftComponentSerializer {
    private static final MinecraftComponentSerializer INSTANCE = new MinecraftComponentSerializer();

    private MinecraftComponentSerializer() {}

    /** False: Adventure's Bukkit platform does not start its NMS facets; the bridge sets Citizens' audiences. */
    public static boolean isSupported() {
        return false;
    }

    public static MinecraftComponentSerializer get() {
        return INSTANCE;
    }

    public Object serialize(Component component) {
        return component;
    }

    public Component deserialize(Object input) {
        return input instanceof Component c ? c : null;
    }
}
