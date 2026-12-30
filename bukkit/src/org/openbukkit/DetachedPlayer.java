// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import org.bukkit.inventory.InventoryView;

/**
 * NMS mode: what a plugin's subclass of {@code CraftPlayer} extends instead (through the
 * generated {@code DetachedPlayer$Open}, {@link Detached#rewrite}): a Bukkit player over a Mojang
 * {@code ServerPlayer} that is not in any world, e.g. InvSee++'s offline player whose data it
 * changes. {@link #loadData} and {@link #saveData} go through the shadow server's {@code
 * playerIo}, i.e. Soulshale's data file (saves only while the player is offline).
 */
public abstract class DetachedPlayer extends org.bukkit.craftbukkit.entity.CraftPlayer
        implements org.bukkit.entity.Player {
    /** Paper's {@code CraftEntity.entity}: the Mojang player. */
    protected net.minecraft.world.entity.Entity entity;

    private org.bukkit.inventory.PlayerInventory inventory;

    /** {@code server}: Paper's {@code CraftServer}, kept by the generated subclass. */
    protected DetachedPlayer(Object server, net.minecraft.server.level.ServerPlayer handle) {
        super(Detached.world(handle), handle.getUUID());
        this.entity = handle;
    }

    @Override
    public String getName() {
        return ((net.minecraft.server.level.ServerPlayer) entity)
                .getGameProfile()
                .name();
    }

    @Override
    public net.kyori.adventure.text.Component displayName() {
        return net.kyori.adventure.text.Component.text(getName());
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getDisplayName() {
        return getName();
    }

    private final org.bukkit.entity.Player.Spigot spigot = new org.bukkit.entity.Player.Spigot() {};

    @Override
    public org.bukkit.entity.Player.Spigot spigot() {
        return spigot;
    }

    @Override
    public boolean isOnline() {
        return false;
    }

    /** The handle's own inventory: what a plugin changes is saved with {@link #saveData}. */
    @Override
    public org.bukkit.inventory.PlayerInventory getInventory() {
        if (inventory == null) {
            inventory =
                    DetachedInventory.create(this, ((net.minecraft.server.level.ServerPlayer) entity).getInventory());
        }
        return inventory;
    }

    @Override
    public InventoryView getOpenInventory() {
        return Detached.view(this, (net.minecraft.server.level.ServerPlayer) entity);
    }

    /** Reads the player's saved data into the handle (CraftBukkit's {@code loadData}). */
    public void loadData() {
        var player = (net.minecraft.server.level.ServerPlayer) entity;
        org.openbukkit.nms.Nms.playerIo()
                .load(player.nameAndId())
                .ifPresent(tag -> player.load(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, player.registryAccess(), tag)));
    }

    /** Saves the handle as the player's data (CraftBukkit's {@code saveData}); refused while it is online. */
    public void saveData() {
        org.openbukkit.nms.Nms.playerIo().save((net.minecraft.server.level.ServerPlayer) entity);
    }
}
