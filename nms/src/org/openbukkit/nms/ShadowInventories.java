// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;

/**
 * The inventories of player mirrors while plugins use them. Mojang's code that plugins run (their
 * own menus, InvSee++'s views of other players) reads and changes a mirror's {@code Inventory},
 * cursor, crafting grid and ender chest directly, so these are kept equal to Soulshale's: from a
 * player's first {@code getInventory()} on (its ender chest from the first {@code
 * getEnderChestInventory()}), for as long as it is used (in the last {@value #KEEP} ticks, or
 * while any plugin menu is open). A sync first writes what plugins changed in the mirror to
 * Soulshale, then reads what changed in Soulshale into the mirror; it runs every tick and around
 * every packet of a plugin menu. Soulshale stays the source of truth: only a slot that both
 * changed within one tick keeps the plugin's change.
 */
final class ShadowInventories {
    private ShadowInventories() {}

    /** Slots of the inventory part: 0–40 as {@code Inventory}, the cursor, the crafting grid. */
    private static final int INVENTORY = 46;

    private static final int CURSOR = 41;
    private static final int CRAFT = 42;
    /** Soulshale's names ({@code /item}) of the synced slots: the inventory part, then the ender chest. */
    private static final String[] SLOTS = new String[INVENTORY + 27];
    /** Ticks a player stays synced after its last use (while no plugin menu is open). */
    private static final int KEEP = 20;

    static {
        for (int i = 0; i < 36; i++) {
            SLOTS[i] = "container." + i;
        }
        SLOTS[36] = "armor.feet";
        SLOTS[37] = "armor.legs";
        SLOTS[38] = "armor.chest";
        SLOTS[39] = "armor.head";
        SLOTS[40] = "weapon.offhand";
        SLOTS[CURSOR] = "player.cursor";
        for (int i = 0; i < 4; i++) {
            SLOTS[CRAFT + i] = "player.crafting." + i;
        }
        for (int i = 0; i < 27; i++) {
            SLOTS[INVENTORY + i] = "enderchest." + i;
        }
    }

    /** A synced player: per slot what the mirror and Soulshale held at the last sync. */
    private static final class Synced {
        final ServerPlayer player;
        final Inventory inventory;
        final PlayerEnderChestContainer ender;
        final List<ItemStack> craft;
        /** {@link Items#snapshot} of the mirror's stack. */
        final Object[] seen = new Object[SLOTS.length];
        /** Soulshale's SNBT; null before the slot was first read. */
        final String[] snbt = new String[SLOTS.length];

        /** The menu whose cursor was synced last. */
        AbstractContainerMenu menu;
        /**
         * A plugin menu opened over the own one: Soulshale's cursor still holds the own menu's
         * stack, which goes back into the inventory first ({@link #returnCursor}).
         */
        boolean returning;

        boolean withEnder;
        int used;
        int synced = -1;

        @SuppressWarnings("unchecked")
        Synced(ServerPlayer player) {
            this.player = player;
            this.inventory = (Inventory) Fields.get(player, Player.class, "inventory");
            this.ender = (PlayerEnderChestContainer) Fields.get(player, Player.class, "enderChestInventory");
            this.craft = (List<ItemStack>)
                    Fields.get(player.inventoryMenu.getCraftSlots(), TransientCraftingContainer.class, "items");
            this.menu = player.inventoryMenu;
            if (!player.containerMenu.getCarried().isEmpty()) {
                this.menu = player.containerMenu;
                if (menu != player.inventoryMenu) {
                    player.inventoryMenu.setCarried(ItemStack.EMPTY);
                }
            }
        }

        ItemStack get(int slot) {
            if (slot < CURSOR) {
                return inventory.getItem(slot);
            }
            if (slot == CURSOR) {
                return player.containerMenu.getCarried();
            }
            return slot < INVENTORY ? craft.get(slot - CRAFT) : ender.getItem(slot - INVENTORY);
        }

        void put(int slot, ItemStack stack) {
            if (Items.assign(get(slot), stack)) {
                return;
            }
            if (slot < CURSOR) {
                inventory.setItem(slot, stack);
            } else if (slot == CURSOR) {
                player.containerMenu.setCarried(stack);
            } else if (slot < INVENTORY) {
                craft.set(slot - CRAFT, stack);
            } else {
                ender.setItem(slot - INVENTORY, stack);
            }
        }
    }

    private static final Map<UUID, Synced> SYNCED = new ConcurrentHashMap<>();
    /** A sync runs (it reads the mirror's fields, so its own calls do not touch). */
    private static boolean busy;

    /**
     * A plugin is about to use a player's inventory (or ender chest): from now on it is synced,
     * and on the server thread brought up to date at once (once per tick).
     */
    static void touch(Player player, boolean ender) {
        if (busy || !(player instanceof ServerPlayer p) || Mirrors.byUuid(p.getUUID()) != p) {
            return;
        }
        Synced s = SYNCED.get(p.getUUID());
        if (s == null || s.player != p) {
            s = new Synced(p);
            SYNCED.put(p.getUUID(), s);
            Nms.ticking();
        }
        s.used = Nms.ticks();
        if (ender && !s.withEnder) {
            s.withEnder = true;
            s.synced = -1;
        }
        if (s.synced != Nms.ticks() && Nms.host().isServerThread()) {
            sync(s);
        }
    }

    /** Syncs every synced player now (around a packet of a plugin menu). */
    static void syncAll() {
        for (Synced s : SYNCED.values()) {
            sync(s);
        }
    }

    /** Before the server closes its own menu for a plugin's: what a closed plugin menu gave back is written. */
    static void opening(ServerPlayer player) {
        Synced s = SYNCED.get(player.getUUID());
        if (s != null && s.player == player) {
            sync(s);
        }
    }

    /** Before a packet of a plugin menu: also gives back what the cursor held when the menu opened. */
    static void settleAll() {
        for (Synced s : SYNCED.values()) {
            settle(s);
        }
    }

    /** A sync outside of any event, in which the server may still use the cursor's stack. */
    private static void settle(Synced s) {
        sync(s);
        if (s.returning && returnCursor(s)) {
            sync(s);
        }
    }

    /**
     * Puts the stack that Soulshale's cursor held when a plugin menu opened into the (just synced)
     * inventory, unless the server did so itself; false when Soulshale does not take it now.
     */
    private static boolean returnCursor(Synced s) {
        UUID uuid = s.player.getUUID();
        String held = Nms.host().item(uuid, SLOTS[CURSOR]);
        if (held == null || !held.equals("{}") && !Nms.host().setItem(uuid, SLOTS[CURSOR], "{}")) {
            return false;
        }
        s.player.inventoryMenu.setCarried(ItemStack.EMPTY);
        s.seen[CURSOR] = Items.snapshot(ItemStack.EMPTY);
        s.snbt[CURSOR] = "{}";
        s.returning = false;
        if (!held.equals("{}")) {
            busy = true;
            try {
                s.inventory.placeItemBackInInventory(
                        Values.item(held), false, net.minecraft.util.Prediction.SERVER_ONLY);
            } finally {
                busy = false;
            }
        }
        return true;
    }

    /** The tick's sync; players no longer used are synced a last time and dropped. */
    static void tick() {
        boolean menus = ShadowMenus.any();
        for (Synced s : SYNCED.values()) {
            UUID uuid = s.player.getUUID();
            if (Mirrors.byUuid(uuid) != s.player) {
                SYNCED.remove(uuid, s);
                continue;
            }
            settle(s);
            if (!menus && Nms.ticks() - s.used > KEEP) {
                SYNCED.remove(uuid, s);
            }
        }
    }

    static boolean idle() {
        return SYNCED.isEmpty();
    }

    /** A player left: Soulshale has its items (the cursor too, which Soulshale puts back itself). */
    static void quit(UUID player) {
        SYNCED.remove(player);
    }

    private static void sync(Synced s) {
        busy = true;
        try {
            ShadowMenus.notice(s.player);
            UUID uuid = s.player.getUUID();
            int n = s.withEnder ? SLOTS.length : INVENTORY;
            AbstractContainerMenu open = s.player.containerMenu;
            if (open != s.menu) {
                // The new menu's empty cursor is no change of the plugin's.
                s.returning = open != s.player.inventoryMenu && (s.returning || s.menu == s.player.inventoryMenu);
            }
            // A player has no body armour or saddle slot in Soulshale: what a plugin put there
            // goes back into the inventory (once there is room).
            for (int slot = 41; slot <= 42; slot++) {
                if (!s.inventory.getItem(slot).isEmpty() && s.inventory.getFreeSlot() != -1) {
                    s.inventory.placeItemBackInInventory(
                            s.inventory.removeItemNoUpdate(slot), false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
            for (int i = 0; i < n; i++) {
                if (i == CURSOR && s.returning) {
                    continue;
                }
                ItemStack stack = s.get(i);
                if (s.snbt[i] != null && Items.changed(stack, s.seen[i])) {
                    String out = Values.snbt(stack);
                    if (Nms.host().setItem(uuid, SLOTS[i], out.isEmpty() ? "{}" : out)) {
                        s.seen[i] = Items.snapshot(stack);
                    }
                }
            }
            // A closed plugin menu gave its cursor's stack back in the mirror: it stays the synced one
            // until Soulshale took that, or the next menu would give the stack back again.
            if (s.returning || !Items.changed(s.get(CURSOR), s.seen[CURSOR])) {
                s.menu = open;
            }
            for (int i = 0; i < n; i++) {
                if (i == CURSOR && s.returning) {
                    continue;
                }
                String now = Nms.host().item(uuid, SLOTS[i]);
                if (now == null || now.equals(s.snbt[i])) {
                    continue;
                }
                // A change of the plugin's that Soulshale did not take yet wins (it is written next).
                if (s.snbt[i] == null || !Items.changed(s.get(i), s.seen[i])) {
                    s.put(i, now.equals("{}") ? ItemStack.EMPTY : Values.item(now));
                    s.seen[i] = Items.snapshot(s.get(i));
                }
                s.snbt[i] = now;
            }
            s.synced = Nms.ticks();
        } finally {
            busy = false;
        }
    }
}
