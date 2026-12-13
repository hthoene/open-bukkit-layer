// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.event.player;

import io.papermc.paper.connection.PlayerCommonConnection;
import io.papermc.paper.dialog.DialogResponseView;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;

/**
 * Compatibility name of the custom click event the server fires (a dialog's or a text's custom
 * action): plugins listen to this class (NpcPlugin), so every {@link PlayerCustomClickEvent} the
 * layer fires is one.
 */
public class PaperPlayerCustomClickEvent extends PlayerCustomClickEvent {
    private final BinaryTagHolder tag;
    private final DialogResponseView response;

    public PaperPlayerCustomClickEvent(
            Key identifier, PlayerCommonConnection connection, BinaryTagHolder tag, DialogResponseView response) {
        super(identifier, connection);
        this.tag = tag;
        this.response = response;
    }

    @Override
    public BinaryTagHolder getTag() {
        return tag;
    }

    @Override
    public DialogResponseView getDialogResponseView() {
        return response;
    }
}
