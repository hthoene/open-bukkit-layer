// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.NamespacedKey;

/** Compatibility name: keys between Bukkit's {@link NamespacedKey} and Mojang's {@code Identifier} (NMS mode). */
public final class CraftNamespacedKey {
    private CraftNamespacedKey() {}

    public static net.minecraft.resources.Identifier toMinecraft(NamespacedKey key) {
        NmsMode.require("CraftNamespacedKey.toMinecraft");
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(key.getNamespace(), key.getKey());
    }

    public static NamespacedKey fromMinecraft(net.minecraft.resources.Identifier id) {
        return new NamespacedKey(id.getNamespace(), id.getPath());
    }

    public static NamespacedKey fromStringOrNull(String text) {
        return NamespacedKey.fromString(text);
    }

    public static NamespacedKey fromString(String text) {
        NamespacedKey key = NamespacedKey.fromString(text);
        if (key == null) {
            throw new IllegalArgumentException("invalid key " + text);
        }
        return key;
    }
}
