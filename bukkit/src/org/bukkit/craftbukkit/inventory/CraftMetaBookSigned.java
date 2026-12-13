// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of a written book's meta in NMS mode (the base of its generated class):
 * plugins cast to it to set the title and author and add pages as Mojang's texts through its
 * {@code internalAddPage} by reflection (TPort). Without NMS mode written books have the layer's
 * book meta, which names no Mojang type.
 */
public abstract class CraftMetaBookSigned extends org.openbukkit.VMetaKinds.VBookMeta {
    protected CraftMetaBookSigned() {}

    /** Adds a page after the others. */
    @SuppressWarnings("unused")
    private void internalAddPage(net.minecraft.network.chat.Component page) {
        addPages(io.papermc.paper.adventure.PaperAdventure.asAdventure(page));
    }
}
