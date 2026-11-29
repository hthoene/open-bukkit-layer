// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import java.util.AbstractList;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * What the members Paper adds to Mojang's classes call ({@code dev.vanillite.nms.boot.MojangLoader}
 * generates them): {@code Entity.getBukkitEntity()}, {@code Level.getWorld()},
 * {@code Level.getCraftServer()}, {@code MinecraftServer.getServer()}, the Bukkit views of
 * menus and the contents lists of containers.
 */
public final class PaperBridge {
    private PaperBridge() {}

    public static Object bukkitEntity(Object entity) {
        return Nms.host().bukkitEntity(entity);
    }

    public static Object bukkitWorld(Object level) {
        return Nms.host().bukkitWorld(((Level) level).dimension().identifier().toString());
    }

    public static Object bukkitServer(Object level) {
        return Nms.host().bukkitServer();
    }

    public static Object server() {
        return Nms.server();
    }

    /** Paper's {@code markDirty}: the value is sent again with the next data update. */
    @SuppressWarnings("unchecked")
    public static void markDirty(Object data, Object accessor) {
        SynchedEntityData d = (SynchedEntityData) data;
        EntityDataAccessor<Object> a = (EntityDataAccessor<Object>) accessor;
        d.set(a, d.get(a), true);
    }

    /** {@code Player.getInventory()} is about to return a player's inventory. */
    public static void inventory(Object player) {
        ShadowInventories.touch((net.minecraft.world.entity.player.Player) player, false);
    }

    /** {@code Player.getEnderChestInventory()} is about to return a player's ender chest. */
    public static void enderChest(Object player) {
        ShadowInventories.touch((net.minecraft.world.entity.player.Player) player, true);
    }

    /** {@code AbstractContainerMenu.getBukkitView()} of a menu that has no own. */
    public static Object bukkitView(Object menu) {
        return Nms.host().bukkitView(menu);
    }

    /** {@code AbstractContainerMenu.transferTo(other, player)}: the player leaves one menu's inventories for another's. */
    public static void transferTo(Object from, Object to, Object player) {
        Nms.host().transferViewers(from, to, player);
    }

    /** {@code Container.getViewers()} of a container that has none of its own: nobody. */
    public static Object viewers(Object container) {
        return List.of();
    }

    /**
     * {@code Container.getContents()} of a container without a list of its own: a live list of
     * its slots ({@code set} puts into the container, {@code clear} empties every slot).
     */
    public static Object contents(Object container) {
        return new Slots((Container) container, 0, ((Container) container).getContainerSize());
    }

    /** {@code Inventory.getArmorContents()}: the armour slots, feet to head. */
    public static Object armor(Object inventory) {
        return new Slots((Container) inventory, 36, 4);
    }

    /** Slots {@code from} to {@code from + size} of a container as a list. */
    private static final class Slots extends AbstractList<ItemStack> {
        private final Container container;
        private final int from;
        private final int size;

        Slots(Container container, int from, int size) {
            this.container = container;
            this.from = from;
            this.size = size;
        }

        @Override
        public ItemStack get(int index) {
            return container.getItem(from + java.util.Objects.checkIndex(index, size));
        }

        @Override
        public ItemStack set(int index, ItemStack stack) {
            ItemStack old = get(index);
            container.setItem(from + index, stack);
            return old;
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public void clear() {
            for (int i = 0; i < size; i++) {
                container.setItem(from + i, ItemStack.EMPTY);
            }
        }
    }
}
