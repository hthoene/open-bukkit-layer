// SPDX-License-Identifier: GPL-3.0-only
package clib.net.kyori.adventure.platform.bukkit;

import clib.net.kyori.adventure.text.Component;

/**
 * Soulshale's stand-in for Adventure's Minecraft component serializer in Citizens (Adventure's
 * own one needs Minecraft's internals and fails without NMS mode): a "Minecraft component" is
 * the Adventure component itself, which the bridge ({@code NMSImpl.sendComponent}) turns into the
 * server's text. Citizens loads Adventure's Bukkit platform under this relocated name; this class
 * comes first in its class path. Written for the Open Bukkit Layer; no code of Adventure.
 */
public final class MinecraftComponentSerializer {
    private static final MinecraftComponentSerializer INSTANCE = new MinecraftComponentSerializer();

    private MinecraftComponentSerializer() {}

    /**
     * True, as on Paper: Citizens then takes its audiences from {@link BukkitAudiences#create},
     * Soulshale's stand-in, which starts none of Adventure's NMS facets.
     */
    public static boolean isSupported() {
        return true;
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
