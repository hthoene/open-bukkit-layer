// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.List;
import net.kyori.adventure.text.Component;

/**
 * Compatibility name of a writable book's meta in NMS mode (book libraries look it up by name).
 * Its pages are plain text, as the layer's {@link org.openbukkit.VMetaKinds.VBookMeta} keeps them.
 */
public abstract class CraftMetaBook extends org.openbukkit.VMetaKinds.VBookMeta {
    protected CraftMetaBook() {}

    /** Paper's page adder that plugins call by reflection: the page as it is, without checks. */
    @SuppressWarnings("unused")
    private void internalAddPage(String page) {
        List<Component> pages = pages();
        pages.add(Component.text(page == null ? "" : page));
        pages(pages);
    }

    @Override
    public CraftMetaBook clone() {
        return (CraftMetaBook) super.clone();
    }
}
