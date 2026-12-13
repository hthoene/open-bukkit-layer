// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

/** Compatibility name of CraftBukkit's version helper. */
public final class Versioning {
    private Versioning() {}

    /** The server's API version, as plugins write it in {@code api-version}. */
    public static String getCurrentApiVersion() {
        return ApiVersion.CURRENT.getVersionString();
    }

    /** The version of the API the server implements ({@code Server.getBukkitVersion()}). */
    public static String getBukkitVersion() {
        return org.bukkit.Bukkit.getBukkitVersion();
    }
}
