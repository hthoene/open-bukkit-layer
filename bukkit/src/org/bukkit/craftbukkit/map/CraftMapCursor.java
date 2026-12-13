// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.map;

import org.openbukkit.NmsMode;

/** Compatibility name: map cursors between Bukkit and Mojang (NMS mode). */
public final class CraftMapCursor {
    private CraftMapCursor() {}

    /** Map cursor types (Mojang's map decoration types). */
    public static final class CraftType {
        private CraftType() {}

        /** Mojang's registered map decoration type of a cursor type (ImageFrame sends its own map decorations). */
        @SuppressWarnings("unchecked")
        public static net.minecraft.core.Holder<net.minecraft.world.level.saveddata.maps.MapDecorationType>
                bukkitToMinecraftHolder(org.bukkit.map.MapCursor.Type type) {
            NmsMode.require("CraftMapCursor.CraftType.bukkitToMinecraftHolder");
            var key = org.bukkit.Registry.MAP_DECORATION_TYPE.getKey(type);
            var holder = key == null ? null : NmsMode.registryHolder("map_decoration_type", key);
            if (holder == null) {
                throw new IllegalArgumentException("no map decoration type " + key);
            }
            return (net.minecraft.core.Holder<net.minecraft.world.level.saveddata.maps.MapDecorationType>) holder;
        }
    }
}
