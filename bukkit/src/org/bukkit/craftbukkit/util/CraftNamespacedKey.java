// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import org.bukkit.NamespacedKey;
import org.openbukkit.NmsMode;

/** Compatibility name: keys between Bukkit's {@link NamespacedKey} and Mojang's {@code Identifier} (NMS mode). */
public final class CraftNamespacedKey {
    private CraftNamespacedKey() {}

    public static net.minecraft.resources.Identifier toMinecraft(NamespacedKey key) {
        NmsMode.require("CraftNamespacedKey.toMinecraft");
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(key.getNamespace(), key.getKey());
    }

    /** The key of a registry's entry. */
    public static <T> net.minecraft.resources.ResourceKey<T> toResourceKey(
            net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry, NamespacedKey key) {
        NmsMode.require("CraftNamespacedKey.toResourceKey");
        return net.minecraft.resources.ResourceKey.create(registry, toMinecraft(key));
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
