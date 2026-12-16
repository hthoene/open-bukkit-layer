// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.map;

import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

/**
 * Compatibility name of map views, the base of the layer's: chat plugins (InteractiveChat) cast
 * a {@link MapView} to it and call {@code render} and the declared {@code isContextual}.
 */
public abstract class CraftMapView implements MapView {
    protected CraftMapView() {}

    private net.minecraft.world.level.saveddata.maps.MapItemSavedData worldMap;

    /** Plugins mark pixels dirty here after drawing into the canvas buffer (NMS mode). */
    @SuppressWarnings("deprecation")
    public void mirrorBuffer(byte[] pixels) {
        if (worldMap == null) {
            var dimension = getWorld() instanceof org.bukkit.craftbukkit.CraftWorld world
                    ? world.getHandle().dimension()
                    : net.minecraft.world.level.Level.OVERWORLD;
            worldMap = net.minecraft.world.level.saveddata.maps.MapItemSavedData.createForClient(
                    getScale().getValue(), isLocked(), dimension);
        }
        worldMap.colors = pixels;
    }

    /** The map as its renderers draw it for {@code player} now, with their cursors. */
    public abstract RenderData render(CraftPlayer player);

    /** Whether a renderer draws per player: then each player sees the map differently. */
    protected boolean isContextual() {
        for (MapRenderer renderer : getRenderers()) {
            if (renderer.isContextual()) {
                return true;
            }
        }
        return false;
    }
}
