// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import dev.vanillite.bukkit.NmsMode;

/** Compatibility name: equipment slots between Bukkit and Mojang (NMS mode). */
public final class CraftEquipmentSlot {
    private CraftEquipmentSlot() {}

    public static net.minecraft.world.entity.EquipmentSlot getNMS(org.bukkit.inventory.EquipmentSlot slot) {
        NmsMode.require("CraftEquipmentSlot.getNMS");
        return switch (slot) {
            case HAND -> net.minecraft.world.entity.EquipmentSlot.MAINHAND;
            case OFF_HAND -> net.minecraft.world.entity.EquipmentSlot.OFFHAND;
            case FEET -> net.minecraft.world.entity.EquipmentSlot.FEET;
            case LEGS -> net.minecraft.world.entity.EquipmentSlot.LEGS;
            case CHEST -> net.minecraft.world.entity.EquipmentSlot.CHEST;
            case HEAD -> net.minecraft.world.entity.EquipmentSlot.HEAD;
            case BODY -> net.minecraft.world.entity.EquipmentSlot.BODY;
            case SADDLE -> net.minecraft.world.entity.EquipmentSlot.SADDLE;
        };
    }

    public static org.bukkit.inventory.EquipmentSlot getSlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND -> org.bukkit.inventory.EquipmentSlot.HAND;
            case OFFHAND -> org.bukkit.inventory.EquipmentSlot.OFF_HAND;
            case FEET -> org.bukkit.inventory.EquipmentSlot.FEET;
            case LEGS -> org.bukkit.inventory.EquipmentSlot.LEGS;
            case CHEST -> org.bukkit.inventory.EquipmentSlot.CHEST;
            case HEAD -> org.bukkit.inventory.EquipmentSlot.HEAD;
            case BODY -> org.bukkit.inventory.EquipmentSlot.BODY;
            case SADDLE -> org.bukkit.inventory.EquipmentSlot.SADDLE;
        };
    }
}
