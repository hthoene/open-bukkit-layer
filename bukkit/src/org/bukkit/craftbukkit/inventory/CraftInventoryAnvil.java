// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.Location;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.AnvilInventory;

/**
 * Compatibility name of the inventory of one of Mojang's anvil menus (NMS mode): the two input
 * slots and the result, as the top of the menu's view ({@code CraftAnvilView}, AnvilGUI). One made
 * with Paper's constructor (a plugin's own anvil menu, InventoryFramework) knows no menu: it keeps
 * the costs a plugin sets, and the menu's view takes them over ({@code CraftAnvilView.updateFromLegacy}).
 */
public class CraftInventoryAnvil extends CraftResultInventory implements AnvilInventory {
    final net.minecraft.world.inventory.AnvilMenu menu;
    private final Location location;
    /** The costs set on an inventory without a menu; -1: not set. */
    private int repairCost = -1, repairCostAmount = -1, maximumRepairCost = -1;

    protected CraftInventoryAnvil(net.minecraft.world.inventory.AnvilMenu menu) {
        super(
                menu.getSlot(net.minecraft.world.inventory.AnvilMenu.INPUT_SLOT).container,
                menu.getSlot(net.minecraft.world.inventory.AnvilMenu.RESULT_SLOT).container);
        this.menu = menu;
        this.location = null;
    }

    /** Paper's constructor: the input and the result slots of an anvil menu. */
    public CraftInventoryAnvil(
            Location location, net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(inventory, resultInventory);
        this.menu = null;
        this.location = location;
    }

    @Override
    public Location getLocation() {
        return location != null ? location : super.getLocation();
    }

    @Override
    public InventoryType getType() {
        return InventoryType.ANVIL;
    }

    @Override
    public String getRenameText() {
        return menu == null ? null : AnvilFields.itemName(menu);
    }

    @Override
    public int getRepairCostAmount() {
        return menu == null ? Math.max(repairCostAmount, 0) : AnvilFields.itemCountCost(menu);
    }

    @Override
    public void setRepairCostAmount(int amount) {
        if (menu == null) {
            repairCostAmount = amount;
        } else {
            AnvilFields.setItemCountCost(menu, amount);
        }
    }

    @Override
    public int getRepairCost() {
        return menu == null ? Math.max(repairCost, 0) : menu.getCost();
    }

    @Override
    public void setRepairCost(int cost) {
        if (menu == null) {
            repairCost = cost;
        } else {
            AnvilFields.setCost(menu, cost);
        }
    }

    @Override
    public int getMaximumRepairCost() {
        return menu == null
                ? maximumRepairCost < 0 ? AnvilFields.MAXIMUM_COST : maximumRepairCost
                : AnvilFields.maximumCost(menu);
    }

    @Override
    public void setMaximumRepairCost(int cost) {
        if (cost < 0) {
            throw new IllegalArgumentException("Maximum repair cost must be positive (or 0)");
        }
        if (menu == null) {
            maximumRepairCost = cost;
        } else {
            AnvilFields.setMaximumCost(menu, cost);
        }
    }

    public boolean isRepairCostSet() {
        return repairCost >= 0;
    }

    public boolean isRepairCostAmountSet() {
        return repairCostAmount >= 0;
    }

    public boolean isMaximumRepairCostSet() {
        return maximumRepairCost >= 0;
    }

    /** The fields of Mojang's anvil menu that have no accessor (public at run time in NMS mode). */
    public static final class AnvilFields {
        private AnvilFields() {}

        /** Vanilla's highest cost before the anvil says "Too Expensive!" (survival). */
        public static final int MAXIMUM_COST = 40;

        private static final java.lang.reflect.Field ITEM_NAME = field("itemName");
        private static final java.lang.reflect.Field ITEM_COUNT_COST = field("repairItemCountCost");
        private static final java.lang.reflect.Field COST = field("cost");
        /** Paper's field (NMS mode adds it). */
        private static final java.lang.reflect.Field MAXIMUM = field("maximumRepairCost");

        private static java.lang.reflect.Field field(String name) {
            try {
                var f = net.minecraft.world.inventory.AnvilMenu.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        public static String itemName(net.minecraft.world.inventory.AnvilMenu menu) {
            try {
                String name = (String) ITEM_NAME.get(menu);
                return name == null || name.isEmpty() ? null : name;
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        public static int itemCountCost(net.minecraft.world.inventory.AnvilMenu menu) {
            try {
                return ITEM_COUNT_COST.getInt(menu);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        public static void setItemCountCost(net.minecraft.world.inventory.AnvilMenu menu, int amount) {
            try {
                ITEM_COUNT_COST.setInt(menu, amount);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        public static void setCost(net.minecraft.world.inventory.AnvilMenu menu, int cost) {
            try {
                ((net.minecraft.world.inventory.DataSlot) COST.get(menu)).set(cost);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        public static int maximumCost(net.minecraft.world.inventory.AnvilMenu menu) {
            try {
                return MAXIMUM.getInt(menu);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        public static void setMaximumCost(net.minecraft.world.inventory.AnvilMenu menu, int cost) {
            try {
                MAXIMUM.setInt(menu, cost);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
