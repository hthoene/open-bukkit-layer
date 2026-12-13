// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of the meta of dyeable items without trims (leather horse armor), with Paper's superclass: plugins look the class
 * and the fields of its superclass up by name (eco reads {@code CraftMetaItem.DATA_TYPE_REGISTRY}
 * through it). The layer's own metas are of generated classes, not of this one.
 */
public abstract class CraftMetaLeatherArmor extends CraftMetaItem {
    protected CraftMetaLeatherArmor() {}
}
