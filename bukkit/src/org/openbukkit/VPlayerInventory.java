// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.util.List;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * A player's inventory in Bukkit's slot order (0–8 hotbar, 9–35 main, 36–39 boots to helmet, 40
 * off hand, 41 body, 42 saddle: Vanilla's {@code Inventory.EQUIPMENT_SLOT_MAPPING}); every slot
 * is read from and written to the server ({@code /item} slot names).
 */
public abstract class VPlayerInventory extends VHumanInventory {
    private static final MethodHandle NEW = Impl.constructor(VPlayerInventory.class, VPlayer.class);
    private static final String[] SLOTS = new String[43];

    static {
        for (int i = 0; i < 36; i++) {
            SLOTS[i] = "container." + i;
        }
        System.arraycopy(EQUIPMENT, 0, SLOTS, 36, EQUIPMENT.length);
    }

    private final VPlayer player;

    /**
     * Slots ({@code /item} names) written inside an event that could not change them at once,
     * with the SNBT written ({@code {}} for empty): reads see them until the write is made after
     * the event, so a handler's own changes count (leftovers of {@code addItem}, a second write).
     */
    private final java.util.Map<String, String> pending = new java.util.HashMap<>();
    /** The last stack read from each slot (SNBT by slot name), for reads where the server cannot answer now ({@link #read}). */
    private final java.util.Map<String, String> lastRead = new java.util.concurrent.ConcurrentHashMap<>();

    protected VPlayerInventory(VPlayer player) {
        this.player = player;
    }

    static PlayerInventory create(VPlayer player) {
        try {
            return (VPlayerInventory) NEW.invokeExact(player);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /**
     * Whether the slots cannot be reached now: during an event of the player's own action (a menu
     * click, breaking a block) the core lends the inventory out.
     */
    private boolean lentOut() {
        if (Events.depth == 0) {
            return false;
        }
        int status = EntityApi.slot(player.getUniqueId(), SLOTS[0], new String[1]);
        return status == SoulCore.status.UNSUPPORTED
                || status == SoulCore.status.WRONG_OWNER
                || status == SoulCore.status.NOT_FOUND;
    }

    /** Runs a change after the running event when the inventory is lent out to it. */
    private boolean deferred(Runnable change) {
        if (!lentOut()) {
            return false;
        }
        Layer.server.scheduler.onWorld(player.worldId(), change);
        return true;
    }

    @Override
    public java.util.HashMap<Integer, ItemStack> addItem(ItemStack... items) {
        if (items == null) {
            throw new IllegalArgumentException("items cannot be null");
        }
        ItemStack[] copy = items.clone();
        if (deferred(() -> super.addItem(copy))) {
            return new java.util.HashMap<>();
        }
        return super.addItem(items);
    }

    @Override
    public java.util.HashMap<Integer, ItemStack> removeItem(ItemStack... items) {
        ItemStack[] copy = items.clone();
        if (deferred(() -> super.removeItem(copy))) {
            return new java.util.HashMap<>();
        }
        return super.removeItem(items);
    }

    private static String name(int index) {
        return index == MAIN_HAND ? "weapon.mainhand" : SLOTS[index];
    }

    /** The stack in a slot as a mirror of it ({@link #MAIN_HAND}: the selected one), null when empty. */
    private VItemStack read(int index) {
        String slot = name(index);
        String[] snbt = new String[1];
        String written = pending.isEmpty() ? null : pending.get(slot);
        if (written != null) {
            snbt[0] = written;
        } else {
            int status = EntityApi.slot(player.getUniqueId(), slot, snbt);
            if (status == SoulCore.status.OK) {
                lastRead.put(slot, snbt[0]);
            } else if ((status == SoulCore.status.WRONG_PHASE || status == SoulCore.status.WRONG_OWNER)
                    && lastRead.containsKey(slot)) {
                // A packet listener on a network thread (InteractiveChat showing the item in a
                // chat line): the server cannot read now, Paper would answer; the last read stands in.
                snbt[0] = lastRead.get(slot);
            } else {
                return player.eventSlot(slot);
            }
        }
        VItemStack v = VItemStack.fromSnbt(snbt[0]);
        return v.isEmpty() ? null : v.mirror(this, index);
    }

    private void write(String slot, VItemStack stack) {
        int w = player.worldId();
        String snbt = stack == null ? "{}" : stack.toSnbt();
        int status = EntityApi.setSlot(player.getUniqueId(), slot, snbt);
        if (status != SoulCore.status.OK
                && Events.depth > 0
                && (status == SoulCore.status.UNSUPPORTED
                        || status == SoulCore.status.WRONG_OWNER
                        || status == SoulCore.status.NOT_FOUND)) {
            pending.put(slot, snbt);
            Layer.server.scheduler.onWorld(w, () -> {
                pending.remove(slot, snbt);
                int later = EntityApi.setSlot(player.getUniqueId(), slot, snbt);
                // A player that left (a quit event's change) has no inventory to change any more.
                if (later != SoulCore.status.WRONG_OWNER && later != SoulCore.status.NOT_FOUND) {
                    Ctx.check(later, "PlayerInventory.setItem");
                }
            });
            return;
        }
        Ctx.check(status, "PlayerInventory.setItem");
    }

    @Override
    VItemStack slot(int index) {
        // as Vanilla's inventory: a slot past its end is empty
        return index >= SLOTS.length && index != MAIN_HAND ? null : read(index);
    }

    @Override
    void put(int index, VItemStack stack) {
        if (index >= SLOTS.length && index != MAIN_HAND) {
            // as Paper: reading past the end is empty, writing fails
            throw new ArrayIndexOutOfBoundsException(index);
        }
        write(name(index), stack);
    }

    /** While the inventory is lent out to the running event the change is written after it. */
    @Override
    public String writeBack(int index, VItemStack stack, String before) {
        if (lentOut()) {
            write(name(index), stack.isEmpty() ? null : stack);
            return VItemStack.Slots.raw(stack);
        }
        return super.writeBack(index, stack, before);
    }

    @Override
    public Player getHolder() {
        return player;
    }

    @Override
    public org.bukkit.inventory.InventoryHolder getHolder(boolean useSnapshot) {
        return player;
    }

    @Override
    public List<HumanEntity> getViewers() {
        List<HumanEntity> viewers = new java.util.ArrayList<>();
        viewers.add(player);
        for (VPlayer p : Layer.server.players.values())
            if (p != player && p.openView != null && p.openView.top == this) viewers.add(p);
        return viewers;
    }

    /**
     * Reads the hand slots, so that packet listeners that show what the player holds while the
     * player's chat goes out (InteractiveChat's {@code [item]}) read them as they are now.
     */
    void readHands() {
        read(MAIN_HAND);
        slot(40);
    }

    @Override
    public int getHeldItemSlot() {
        return (int) player.get(SoulEntities.prop.PLAYER_SELECTED_SLOT);
    }

    @Override
    public void setHeldItemSlot(int slot) {
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("Slot is not between 0 and 8 inclusive");
        }
        player.set(SoulEntities.prop.PLAYER_SELECTED_SLOT, slot);
    }
}
