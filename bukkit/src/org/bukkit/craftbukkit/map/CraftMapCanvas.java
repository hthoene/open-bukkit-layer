// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.map;

import org.bukkit.map.MapCanvas;

/** Plugins drawing directly into the renderer's colour buffer look this method up by name. */
public abstract class CraftMapCanvas implements MapCanvas {
    public abstract byte[] getBuffer();
}
