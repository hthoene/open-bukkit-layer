// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.map;

import java.util.ArrayList;
import org.bukkit.map.MapCursor;

/**
 * Compatibility name of a map as its renderers drew it for one player: its colours
 * ({@code buffer}, 128 × 128) and the cursors of its canvases ({@code cursors}). Chat plugins
 * (InteractiveChat) read both fields by name to show a map item.
 */
public final class RenderData {
    public byte[] buffer;
    public final ArrayList<MapCursor> cursors = new ArrayList<>();

    public RenderData(byte[] buffer) {
        this.buffer = buffer;
    }
}
