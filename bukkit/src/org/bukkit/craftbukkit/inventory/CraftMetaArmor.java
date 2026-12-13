// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of the meta of armor that takes trims (Paper's base of armor metas), with Paper's superclass: plugins look the class
 * and the fields of its superclass up by name (eco reads {@code CraftMetaItem.DATA_TYPE_REGISTRY}
 * through it). The layer's own metas are of generated classes, not of this one.
 */
public abstract class CraftMetaArmor extends CraftMetaItem {
    protected CraftMetaArmor() {}
}
