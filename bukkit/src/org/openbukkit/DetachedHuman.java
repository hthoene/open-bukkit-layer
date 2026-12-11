// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import org.bukkit.inventory.InventoryView;

/**
 * NMS mode: what a plugin's subclass of {@code CraftHumanEntity} extends instead (through the
 * generated {@code DetachedHuman$Open}, {@link Detached#rewrite}): a Bukkit view of a Mojang
 * player that is not in any world, e.g. InvSee++'s offline target loaded from its data file.
 * {@code getHandle()} is that player.
 */
public abstract class DetachedHuman extends org.bukkit.craftbukkit.entity.CraftHumanEntity {
    /** Paper's {@code CraftEntity.entity}: the Mojang player. */
    protected net.minecraft.world.entity.Entity entity;

    /** {@code server}: Paper's {@code CraftServer}, kept by the generated subclass. */
    protected DetachedHuman(Object server, net.minecraft.world.entity.player.Player handle) {
        super(Detached.world(handle), handle.getUUID());
        this.entity = handle;
    }

    @Override
    public String getName() {
        return ((net.minecraft.world.entity.player.Player) entity)
                .getGameProfile()
                .name();
    }

    @Override
    public InventoryView getOpenInventory() {
        return Detached.view(this, (net.minecraft.world.entity.player.Player) entity);
    }
}
