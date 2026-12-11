// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.bukkit.event.inventory.InventoryOpenEvent;

/**
 * The CraftBukkit event calls that plugins in NMS mode use around Mojang's code (OpenInv opens
 * its menus through {@link #callInventoryOpenEvent}). Only in NMS mode: it names Mojang's types.
 */
public final class CraftEventFactory {
    private CraftEventFactory() {}

    /** Paper's {@code AbstractContainerMenu.getBukkitView()} (added when NMS mode loads the class, or the plugin's own). */
    private static final java.lang.invoke.MethodHandle VIEW;

    static {
        try {
            VIEW = java.lang.invoke.MethodHandles.publicLookup()
                    .findVirtual(
                            AbstractContainerMenu.class,
                            "getBukkitView",
                            java.lang.invoke.MethodType.methodType(org.bukkit.inventory.InventoryView.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static org.bukkit.inventory.InventoryView view(AbstractContainerMenu menu) {
        try {
            return (org.bukkit.inventory.InventoryView) VIEW.invokeExact(menu);
        } catch (Throwable t) {
            throw new IllegalStateException("getBukkitView", t);
        }
    }

    /** Bukkit's open event for a menu a plugin opens itself: the menu, null when a listener cancelled it. */
    public static AbstractContainerMenu callInventoryOpenEvent(ServerPlayer player, AbstractContainerMenu menu) {
        return callInventoryOpenEvent(player, menu, false);
    }

    /** As {@link #callInventoryOpenEvent(ServerPlayer, AbstractContainerMenu)}; {@code cancelled}: the event starts cancelled. */
    public static AbstractContainerMenu callInventoryOpenEvent(
            ServerPlayer player, AbstractContainerMenu menu, boolean cancelled) {
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        InventoryOpenEvent event = new InventoryOpenEvent(view(menu));
        event.setCancelled(cancelled);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled() ? null : menu;
    }
}
