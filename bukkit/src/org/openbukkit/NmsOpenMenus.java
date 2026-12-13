// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import net.kyori.adventure.text.Component;

/**
 * NMS mode: {@code HumanEntity.openInventory} of an inventory over one of Mojang's containers, as
 * Paper: a container that makes its own menu ({@code MenuProvider}, a plugin's workstation menu as
 * InventoryFramework's) opens that menu for the player's mirror, under the container's name, with
 * Bukkit's open event (a cancelled one opens nothing) and the title a listener chose. The menu
 * does not check the player's reach ({@code checkReachable}). Only NMS mode loads it.
 */
final class NmsOpenMenus {
    private NmsOpenMenus() {}

    /** The open menu's view, null when nothing opened. */
    static org.bukkit.inventory.InventoryView open(VPlayer player, VMojangInventory inventory) {
        Object container = inventory instanceof org.bukkit.craftbukkit.inventory.CraftInventory craft
                ? craft.getInventory()
                : null;
        if (!(container instanceof net.minecraft.world.MenuProvider provider)) {
            throw new UnsupportedOperationException("Open Bukkit Layer: an inventory over one of Mojang's containers"
                    + " opens only when its container makes its menu (MenuProvider)");
        }
        net.minecraft.server.level.ServerPlayer p = org.openbukkit.nms.Nms.player(player.getUniqueId());
        if (p == null) {
            return null;
        }
        var before = p.containerMenu;
        Component[] title = new Component[1];
        p.openMenu(new net.minecraft.world.MenuProvider() {
            @Override
            public net.minecraft.world.inventory.AbstractContainerMenu createMenu(
                    int id,
                    net.minecraft.world.entity.player.Inventory own,
                    net.minecraft.world.entity.player.Player who) {
                var menu = provider.createMenu(id, own, who);
                if (menu == null) {
                    return null;
                }
                NmsPaperMembers.set(NmsPaperMembers.CHECK_REACHABLE, menu, false);
                retitle(menu, io.papermc.paper.adventure.PaperAdventure.asAdventure(provider.getDisplayName()));
                var opened = org.bukkit.craftbukkit.event.CraftEventFactory.callInventoryOpenEventWithTitle(p, menu);
                title[0] = opened.getFirst();
                if (title[0] != null) {
                    retitle(menu, title[0]);
                }
                return opened.getSecond();
            }

            @Override
            public net.minecraft.network.chat.Component getDisplayName() {
                return title[0] != null
                        ? io.papermc.paper.adventure.PaperAdventure.asVanilla(title[0])
                        : provider.getDisplayName();
            }
        });
        if (p.containerMenu == before || p.containerMenu == p.inventoryMenu) {
            return null;
        }
        return (org.bukkit.inventory.InventoryView) NmsPaperMembers.call(NmsPaperMembers.BUKKIT_VIEW, p.containerMenu);
    }

    /** The title of a menu's view (Paper's view reads the menu's title, which its open sets). */
    private static void retitle(net.minecraft.world.inventory.AbstractContainerMenu menu, Component title) {
        if (NmsPaperMembers.call(NmsPaperMembers.BUKKIT_VIEW, menu) instanceof VInventoryView view) {
            view.title = title;
        }
    }
}
