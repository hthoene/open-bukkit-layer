// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;

/**
 * A Bukkit inventory over one of Mojang's containers (NMS mode, {@code CraftInventory}): every
 * slot is the container's own; a stack read is a mirror of the container's stack. Its code names
 * no Mojang type (the work is {@link NmsBridge}'s), and only NMS mode loads it.
 */
public abstract class VMojangInventory extends VInventory {
    /** Mojang's {@code Container}. */
    protected final Object container;

    protected VMojangInventory(Object container) {
        this.container = container;
    }

    @Override
    VItemStack slot(int index) {
        return NmsBridge.containerItem(container, index);
    }

    @Override
    void put(int index, VItemStack stack) {
        NmsBridge.containerSet(container, index, stack);
    }

    @Override
    public int getSize() {
        return NmsBridge.containerSize(container);
    }

    @Override
    public int getMaxStackSize() {
        return NmsBridge.containerMaxStack(container);
    }

    @Override
    public void setMaxStackSize(int size) {
        NmsBridge.containerSetMaxStack(container, size);
    }

    @Override
    public List<HumanEntity> getViewers() {
        return NmsBridge.containerViewers(container);
    }

    @Override
    public InventoryHolder getHolder() {
        return NmsBridge.containerOwner(container);
    }

    @Override
    public InventoryHolder getHolder(boolean useSnapshot) {
        return getHolder();
    }

    @Override
    public Location getLocation() {
        return NmsBridge.containerLocation(container);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.CHEST;
    }
}
