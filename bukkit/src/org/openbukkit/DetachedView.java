// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.jvm.Native;

/**
 * NMS mode: the Bukkit view of a detached player's own menu ({@link DetachedHuman}): the
 * crafting grid on top (CraftBukkit's {@code CraftInventoryCrafting}), its inventory below.
 */
public abstract class DetachedView implements InventoryView {
    private static final class New {
        static final java.lang.invoke.MethodHandle VIEW =
                Impl.constructor(DetachedView.class, HumanEntity.class, Object.class);
    }

    private final HumanEntity player;
    /** The player's {@code InventoryMenu}. */
    private final Object menu;

    protected DetachedView(HumanEntity player, Object menu) {
        this.player = player;
        this.menu = menu;
    }

    static InventoryView create(HumanEntity player, Object menu) {
        try {
            return (InventoryView) New.VIEW.invoke(player, menu);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    private net.minecraft.world.inventory.AbstractContainerMenu menu() {
        return (net.minecraft.world.inventory.AbstractContainerMenu) menu;
    }

    @Override
    public Inventory getTopInventory() {
        var m = menu();
        if (m instanceof net.minecraft.world.inventory.InventoryMenu own) {
            return new org.bukkit.craftbukkit.inventory.CraftInventoryCrafting(own.getCraftSlots());
        }
        return new org.bukkit.craftbukkit.inventory.CraftInventory(
                m.slots.isEmpty() ? new net.minecraft.world.SimpleContainer(0) : m.getSlot(0).container);
    }

    @Override
    public Inventory getBottomInventory() {
        return new org.bukkit.craftbukkit.inventory.CraftInventory(
                ((org.bukkit.craftbukkit.entity.CraftHumanEntity) player)
                        .getHandle()
                        .getInventory());
    }

    @Override
    public HumanEntity getPlayer() {
        return player;
    }

    @Override
    public InventoryType getType() {
        return menu() instanceof net.minecraft.world.inventory.InventoryMenu
                ? InventoryType.CRAFTING
                : getTopInventory().getType();
    }

    @Override
    public ItemStack getCursor() {
        return NmsMode.toBukkit(menu().getCarried(), false);
    }

    @Override
    public int countSlots() {
        return menu().slots.size();
    }

    @Override
    public String getTitle() {
        return "Crafting";
    }

    @Override
    public String getOriginalTitle() {
        return getTitle();
    }

    @Override
    public Component title() {
        return Component.text(getTitle());
    }
}
