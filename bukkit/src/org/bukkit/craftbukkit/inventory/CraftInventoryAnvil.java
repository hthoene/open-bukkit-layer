// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.AnvilInventory;

/**
 * Compatibility name of the inventory of one of Mojang's anvil menus (NMS mode): the two input
 * slots and the result, as the top of the menu's view ({@code CraftAnvilView}, AnvilGUI).
 */
public abstract class CraftInventoryAnvil extends CraftInventory implements AnvilInventory {
    final net.minecraft.world.inventory.AnvilMenu menu;

    protected CraftInventoryAnvil(net.minecraft.world.inventory.AnvilMenu menu) {
        super(new net.minecraft.world.CompoundContainer(
                menu.getSlot(net.minecraft.world.inventory.AnvilMenu.INPUT_SLOT).container,
                menu.getSlot(net.minecraft.world.inventory.AnvilMenu.RESULT_SLOT).container));
        this.menu = menu;
    }

    @Override
    public InventoryType getType() {
        return InventoryType.ANVIL;
    }

    @Override
    public String getRenameText() {
        return AnvilFields.itemName(menu);
    }

    @Override
    public int getRepairCostAmount() {
        return AnvilFields.itemCountCost(menu);
    }

    @Override
    public void setRepairCostAmount(int amount) {
        AnvilFields.setItemCountCost(menu, amount);
    }

    @Override
    public int getRepairCost() {
        return menu.getCost();
    }

    @Override
    public void setRepairCost(int cost) {
        AnvilFields.setCost(menu, cost);
    }

    @Override
    public int getMaximumRepairCost() {
        return AnvilFields.MAXIMUM_COST;
    }

    /** The fields of Mojang's anvil menu that have no accessor (public at run time in NMS mode). */
    public static final class AnvilFields {
        private AnvilFields() {}

        /** Vanilla's highest cost before the anvil says "Too Expensive!" (survival). */
        public static final int MAXIMUM_COST = 40;

        private static final java.lang.reflect.Field ITEM_NAME = field("itemName");
        private static final java.lang.reflect.Field ITEM_COUNT_COST = field("repairItemCountCost");
        private static final java.lang.reflect.Field COST = field("cost");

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
    }
}
