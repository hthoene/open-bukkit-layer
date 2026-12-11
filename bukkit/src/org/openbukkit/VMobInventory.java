// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.util.List;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.jvm.Native;

/**
 * The 8 slots of a villager's or wandering trader's own inventory ({@code AbstractVillager.getInventory}),
 * read from and written to the server as {@code /item} names them ({@code mob.inventory.<n>}).
 */
public abstract class VMobInventory extends VInventory {
    private static final MethodHandle NEW = Impl.constructor(VMobInventory.class, Entity.class);
    /** {@code AbstractVillager}'s {@code SimpleContainer} size. */
    private static final int SIZE = 8;

    private final Entity mob;

    protected VMobInventory(Entity mob) {
        this.mob = mob;
    }

    static VMobInventory create(Entity mob) {
        try {
            return (VMobInventory) NEW.invokeExact(mob);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    VItemStack slot(int index) {
        String[] snbt = new String[1];
        if (EntityApi.slot(mob.getUniqueId(), "mob.inventory." + index, snbt) != SoulCore.status.OK) {
            return null;
        }
        VItemStack v = VItemStack.fromSnbt(snbt[0]);
        return v.isEmpty() ? null : v.mirror(this, index);
    }

    @Override
    void put(int index, VItemStack stack) {
        Ctx.check(
                EntityApi.setSlot(mob.getUniqueId(), "mob.inventory." + index, stack == null ? "{}" : stack.toSnbt()),
                "Inventory.setItem");
    }

    @Override
    public int getSize() {
        return SIZE;
    }

    @Override
    public InventoryHolder getHolder() {
        return mob instanceof InventoryHolder h ? h : null;
    }

    @Override
    public InventoryHolder getHolder(boolean useSnapshot) {
        return getHolder();
    }

    @Override
    public List<HumanEntity> getViewers() {
        return List.of();
    }

    @Override
    public InventoryType getType() {
        return InventoryType.CHEST;
    }
}
