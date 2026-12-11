// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import net.kyori.adventure.text.Component;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.NmsMode;
import org.openbukkit.VInventory;
import org.openbukkit.VInventoryView;
import org.openbukkit.VPlayer;

/**
 * Compatibility name of the Bukkit view of one of Mojang's menus (NMS mode): a menu a plugin
 * runs that has no view of its own ({@code AbstractContainerMenu.getBukkitView()}). The top is
 * the container of the menu's first slot; the cursor is the menu's.
 */
public class CraftInventoryView extends VInventoryView {
    private final Object menu;

    protected CraftInventoryView(VPlayer player, VInventory top, Component title, Object menu) {
        super(player, top, title);
        this.menu = menu;
    }

    /** CraftBukkit's constructor: plugins make the views of their own menus with it (OpenInv). */
    public CraftInventoryView(
            org.bukkit.entity.HumanEntity player,
            org.bukkit.inventory.Inventory viewing,
            net.minecraft.world.inventory.AbstractContainerMenu container) {
        this((VPlayer) player, viewing instanceof VInventory v ? v : top(container), Component.empty(), container);
    }

    /** The container of a menu's first slot as an inventory. */
    private static VInventory top(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return new CraftInventory(
                menu.slots.isEmpty() ? new net.minecraft.world.SimpleContainer(0) : menu.getSlot(0).container);
    }

    public net.minecraft.world.inventory.AbstractContainerMenu getHandle() {
        return (net.minecraft.world.inventory.AbstractContainerMenu) menu;
    }

    @Override
    public ItemStack getCursor() {
        return NmsMode.toBukkit(getHandle().getCarried(), false);
    }

    @Override
    public void setCursor(ItemStack item) {
        getHandle().setCarried((net.minecraft.world.item.ItemStack) NmsMode.toMojang(item));
    }

    @Override
    public org.bukkit.inventory.MenuType getMenuType() {
        return CraftMenuType.minecraftToBukkit(getHandle().getType());
    }

    /** Sends the player's open menu again under a new title (CraftBukkit's helper). */
    public static void sendInventoryTitleChange(InventoryView view, String title) {
        NmsMode.retitle(view.getPlayer(), title);
    }
}
