// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.event.skin;

import org.geysermc.floodgate.api.player.FloodgatePlayer;

/** Fired when Floodgate applies a Bedrock player's skin. Soulshale applies none, so it never fires. */
public interface SkinApplyEvent {
    FloodgatePlayer player();

    SkinData currentSkin();

    SkinData newSkin();

    SkinApplyEvent newSkin(SkinData skin);

    boolean isCancelled();

    void setCancelled(boolean cancelled);

    /** A skin texture value with its signature. */
    interface SkinData {
        String value();

        String signature();
    }
}
