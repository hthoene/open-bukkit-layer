// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import io.papermc.paper.adventure.PaperAdventure;
import java.util.List;
import net.kyori.adventure.text.Component;

/**
 * Compatibility name of a written book's meta in NMS mode: plugins cast a written book's meta to
 * it, set title and author through it and add pages as Mojang's texts through its private
 * {@code internalAddPage} (TPort's books).
 */
public abstract class CraftMetaBookSigned extends org.openbukkit.VMetaKinds.VBookMeta {
    protected CraftMetaBookSigned() {}

    /** Paper's page adder that plugins call by reflection: the text as it is, without checks. */
    @SuppressWarnings("unused")
    private void internalAddPage(net.minecraft.network.chat.Component page) {
        List<Component> pages = pages();
        pages.add(page == null ? Component.empty() : PaperAdventure.asAdventure(page));
        pages(pages);
    }

    @Override
    public CraftMetaBookSigned clone() {
        return (CraftMetaBookSigned) super.clone();
    }
}
