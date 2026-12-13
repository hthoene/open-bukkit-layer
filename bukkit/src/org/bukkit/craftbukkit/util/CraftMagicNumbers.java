// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import net.minecraft.core.registries.BuiltInRegistries;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.openbukkit.NmsMode;

/** Compatibility name: Bukkit's {@link Material} and Mojang's items and blocks by their keys (NMS mode). */
public final class CraftMagicNumbers {
    private CraftMagicNumbers() {}

    /** CraftBukkit's instance (its {@code UnsafeValues}); the instance methods go to {@link Bukkit#getUnsafe()}. */
    public static final CraftMagicNumbers INSTANCE = new CraftMagicNumbers();

    @SuppressWarnings("deprecation")
    public Material getMaterial(String material, int version) {
        return Bukkit.getUnsafe().getMaterial(material, version);
    }

    @SuppressWarnings("deprecation")
    public int getDataVersion() {
        return Bukkit.getUnsafe().getDataVersion();
    }

    /** Paper's JSON form of a stack ({@code UnsafeValues.serializeItemAsJson}). */
    public com.google.gson.JsonObject serializeItemAsJson(org.bukkit.inventory.ItemStack itemStack) {
        return Bukkit.getUnsafe().serializeItemAsJson(itemStack);
    }

    public static net.minecraft.world.item.Item getItem(Material material) {
        NmsMode.require("CraftMagicNumbers.getItem");
        return material == null
                ? null
                : BuiltInRegistries.ITEM.getValue(CraftNamespacedKey.toMinecraft(material.getKey()));
    }

    public static net.minecraft.world.level.block.Block getBlock(Material material) {
        NmsMode.require("CraftMagicNumbers.getBlock");
        return material == null
                ? null
                : BuiltInRegistries.BLOCK.getValue(CraftNamespacedKey.toMinecraft(material.getKey()));
    }

    public static Material getMaterial(net.minecraft.world.item.Item item) {
        return Material.matchMaterial(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    public static Material getMaterial(net.minecraft.world.level.block.Block block) {
        return Material.matchMaterial(BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    public static net.minecraft.world.level.block.state.BlockState getBlockState(Material material) {
        net.minecraft.world.level.block.Block block = getBlock(material);
        return block == null ? null : block.defaultBlockState();
    }

    /** The block state of a legacy material with a data value (ProtocolLib's {@code WrappedBlockData}). */
    public static net.minecraft.world.level.block.state.BlockState getBlock(Material material, byte data) {
        NmsMode.require("CraftMagicNumbers.getBlock");
        org.bukkit.block.data.BlockData block = org.openbukkit.LegacyMaterials.blockData(material, data);
        return block == null
                ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : ((org.bukkit.craftbukkit.block.data.CraftBlockData) block).getState();
    }

    @SuppressWarnings("deprecation")
    public static net.minecraft.world.level.block.state.BlockState getBlock(org.bukkit.material.MaterialData data) {
        return getBlock(data.getItemType(), data.getData());
    }

    /** The legacy material and data value of a block state. */
    public static org.bukkit.material.MaterialData getMaterial(net.minecraft.world.level.block.state.BlockState state) {
        NmsMode.require("CraftMagicNumbers.getMaterial");
        return org.openbukkit.LegacyMaterials.data(org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state));
    }

    /** The legacy data value of a block state (ProtocolLib's {@code WrappedBlockData.getData}). */
    @SuppressWarnings("deprecation")
    public static byte toLegacyData(net.minecraft.world.level.block.state.BlockState state) {
        return getMaterial(state).getData();
    }
}
