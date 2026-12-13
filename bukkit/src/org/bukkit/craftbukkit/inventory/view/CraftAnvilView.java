// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import net.kyori.adventure.text.Component;
import org.bukkit.craftbukkit.inventory.CraftInventoryAnvil;
import org.bukkit.craftbukkit.inventory.CraftInventoryAnvil.AnvilFields;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.view.AnvilView;
import org.openbukkit.VInventory;
import org.openbukkit.VPlayer;

/**
 * Compatibility name of the Bukkit view of one of Mojang's anvil menus that a plugin runs (NMS
 * mode): Paper's {@code AnvilMenu.getBukkitView()} returns it (AnvilGUI reads its top inventory
 * through it), and plugins make the views of their own anvil menus with Paper's constructor
 * (InventoryFramework). The top is the menu's {@code CraftInventoryAnvil}.
 */
public class CraftAnvilView extends CraftInventoryView implements AnvilView {
    /** Paper's flag; Mojang's anvil code in NMS mode does not read it. */
    private boolean bypassEnchantmentLevelRestriction;

    protected CraftAnvilView(VPlayer player, VInventory top, Component title, Object menu) {
        super(player, top, title, menu);
    }

    /** Paper's constructor. */
    public CraftAnvilView(
            HumanEntity player, AnvilInventory viewing, net.minecraft.world.inventory.AnvilMenu container) {
        super(player, viewing, container);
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
        return AnvilFields.maximumCost(anvil());
    }

    @Override
    public void setMaximumRepairCost(int cost) {
        if (cost < 0) {
            throw new IllegalArgumentException("Maximum repair cost must be positive (or 0)");
        }
        AnvilFields.setMaximumCost(anvil(), cost);
    }

    @Override
    public boolean bypassesEnchantmentLevelRestriction() {
        return bypassEnchantmentLevelRestriction;
    }

    @Override
    public void bypassEnchantmentLevelRestriction(boolean bypass) {
        bypassEnchantmentLevelRestriction = bypass;
    }

    /** The costs a plugin set on an anvil inventory without a menu go to this view's menu (Paper's helper). */
    public void updateFromLegacy(CraftInventoryAnvil legacy) {
        if (legacy.isRepairCostSet()) {
            setRepairCost(legacy.getRepairCost());
        }
        if (legacy.isRepairCostAmountSet()) {
            setRepairItemCountCost(legacy.getRepairCostAmount());
        }
        if (legacy.isMaximumRepairCostSet()) {
            setMaximumRepairCost(legacy.getMaximumRepairCost());
        }
    }
}
