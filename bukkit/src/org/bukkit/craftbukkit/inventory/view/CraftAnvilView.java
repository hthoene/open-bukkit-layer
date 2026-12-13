// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import net.kyori.adventure.text.Component;
import org.bukkit.craftbukkit.inventory.CraftInventoryAnvil.AnvilFields;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.view.AnvilView;
import org.openbukkit.VInventory;
import org.openbukkit.VPlayer;

/**
 * Compatibility name of the Bukkit view of one of Mojang's anvil menus that a plugin runs (NMS
 * mode): Paper's {@code AnvilMenu.getBukkitView()} returns it (AnvilGUI reads its top inventory
 * through it). The top is the menu's {@code CraftInventoryAnvil}.
 */
public abstract class CraftAnvilView extends CraftInventoryView implements AnvilView {
    protected CraftAnvilView(VPlayer player, VInventory top, Component title, Object menu) {
        super(player, top, title, menu);
    }

    private net.minecraft.world.inventory.AnvilMenu anvil() {
        return (net.minecraft.world.inventory.AnvilMenu) getHandle();
    }

    @Override
    public AnvilInventory getTopInventory() {
        return (AnvilInventory) super.getTopInventory();
    }

    @Override
    public String getRenameText() {
        return AnvilFields.itemName(anvil());
    }

    @Override
    public int getRepairItemCountCost() {
        return AnvilFields.itemCountCost(anvil());
    }

    @Override
    public void setRepairItemCountCost(int amount) {
        AnvilFields.setItemCountCost(anvil(), amount);
    }

    @Override
    public int getRepairCost() {
        return anvil().getCost();
    }

    @Override
    public void setRepairCost(int cost) {
        AnvilFields.setCost(anvil(), cost);
    }

    @Override
    public int getMaximumRepairCost() {
        return AnvilFields.MAXIMUM_COST;
    }
}
