// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.dialog;

import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.minecraft.nbt.CompoundTag;

/**
 * The inputs a player sent with a dialog's custom click, Paper's class: dialog libraries read the
 * compound of its {@code payload} field by reflection (its keys), so the values stay a Mojang
 * compound tag.
 */
public class PaperDialogResponseView implements DialogResponseView {
    private final CompoundTag payload;

    private PaperDialogResponseView(CompoundTag payload) {
        this.payload = payload;
    }

    public static DialogResponseView createUnvalidatedResponse(CompoundTag payload) {
        return new PaperDialogResponseView(payload);
    }

    @Override
    public BinaryTagHolder payload() {
        return BinaryTagHolder.binaryTagHolder(payload.toString());
    }

    @Override
    public String getText(String key) {
        return payload.contains(key) ? payload.getString(key).orElse(null) : null;
    }

    @Override
    public Boolean getBoolean(String key) {
        return payload.contains(key) ? payload.getBoolean(key).orElse(null) : null;
    }

    @Override
    public Float getFloat(String key) {
        return payload.contains(key) ? payload.getFloat(key).orElse(null) : null;
    }
}
