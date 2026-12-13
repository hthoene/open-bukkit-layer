// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.loot.LootTable;

/**
 * Compatibility name of the server's loot tables (the base of the layer's) and the conversions
 * plugins use between Mojang's loot table keys and Bukkit's tables (NMS mode: the CommandAPI's
 * loot table arguments). A table is looked up as {@link Bukkit#getLootTable} does: null for one
 * the loaded data packs do not have.
 */
public abstract class CraftLootTable implements LootTable {
    protected CraftLootTable() {}

    public static LootTable minecraftToBukkit(net.minecraft.resources.Identifier id) {
        return id == null ? null : Bukkit.getLootTable(CraftNamespacedKey.fromMinecraft(id));
    }

    public static LootTable minecraftToBukkit(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> key) {
        return key == null ? null : Bukkit.getLootTable(minecraftToBukkitKey(key));
    }

    public static NamespacedKey minecraftToBukkitKey(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> key) {
        return key == null ? null : CraftNamespacedKey.fromMinecraft(key.identifier());
    }

    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>
            bukkitToMinecraft(LootTable table) {
        return table == null ? null : bukkitKeyToMinecraft(table.getKey());
    }

    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>
            bukkitKeyToMinecraft(NamespacedKey key) {
        return key == null
                ? null
                : CraftNamespacedKey.toResourceKey(net.minecraft.core.registries.Registries.LOOT_TABLE, key);
    }
}
