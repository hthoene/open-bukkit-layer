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
 * Entity inventories backed by the server's container slots or {@code mob.inventory.<n>}.
 */
public abstract class VMobInventory extends VInventory {
    private static final MethodHandle NEW = Impl.constructor(VMobInventory.class, Entity.class);
    private final NativeBatch.Holder container;

    private final Entity mob;

    protected VMobInventory(Entity mob) {
        this.mob = mob;
        container = mob instanceof org.bukkit.entity.ChestBoat || mob instanceof org.bukkit.entity.Minecart
                ? NativeBatch.Holder.entity(mob.getUniqueId())
                : null;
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
        String[] snbt = container == null ? new String[1] : NativeBatch.slots(container, index, 1);
        if (snbt == null
                || container == null
                        && EntityApi.slot(mob.getUniqueId(), "mob.inventory." + index, snbt) != SoulCore.STATUS_OK) {
            return null;
        }
        VItemStack v = VItemStack.fromSnbt(snbt[0]);
        return v.isEmpty() ? null : v.mirror(this, index);
    }

    @Override
    void put(int index, VItemStack stack) {
        if (container != null) {
            Ctx.check(
                    NativeBatch.setSlots(container, index, new org.bukkit.inventory.ItemStack[] {stack}),
                    "Inventory.setItem");
            return;
        }
        Ctx.check(
                EntityApi.setSlot(mob.getUniqueId(), "mob.inventory." + index, stack == null ? "{}" : stack.toSnbt()),
                "Inventory.setItem");
    }

    @Override
    void putAll(int first, VItemStack[] stacks) {
        if (container != null) {
            Ctx.check(NativeBatch.setSlots(container, first, stacks), "Inventory.setItem");
            return;
        }
        withHandles(
                stacks,
                (i, handle) -> Ctx.check(
                        EntityApi.setSlot(mob.getUniqueId(), "mob.inventory." + (first + i), handle),
                        "Inventory.setItem"));
    }

    /** A container entity (a chest or hopper minecart, a chest boat) with a menu of its own, else null. */
    Entity containerEntity() {
        return container != null ? mob : null;
    }

    @Override
    public int getSize() {
        if (mob instanceof org.bukkit.entity.Allay) return 1;
        if (container == null) return 8;
        return mob instanceof org.bukkit.entity.minecart.HopperMinecart ? 5 : 27;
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
        return VPlayerMenus.entityViewers(this);
    }

    @Override
    public InventoryType getType() {
        return mob instanceof org.bukkit.entity.minecart.HopperMinecart ? InventoryType.HOPPER : InventoryType.CHEST;
    }
}
