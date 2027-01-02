// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.events;

import org.bukkit.plugin.Plugin;

/** Called after a packet was handed to the player's connection ({@link NetworkMarker#addPostListener}). */
public interface PacketPostListener {
    Plugin getPlugin();

    void onPostEvent(PacketEvent event);
}
