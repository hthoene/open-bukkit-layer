// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.PlayerInventory;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.jvm.Native;

/**
 * The inventory of a player NPC (a plugin's player entity on the server's mannequin, such as a
 * Citizens NPC): as on Paper, where such an NPC is a player, the selected hotbar slot, the armour
 * and the off hand are its equipment on the server ({@code /item} slot names); the other 35 slots
 * only live here, as the mannequin has no inventory. The NPC never picks up or drops them.
 */
public abstract class VNpcInventory extends VHumanInventory {
    private static final MethodHandle NEW = Impl.constructor(VNpcInventory.class, VEntity.class);

    private final VEntity npc;
    /** Slots 0–35 except the selected one, which is the main hand on the server. */
    private final VItemStack[] items = new VItemStack[36];
    /** The selected hotbar slot. */
    private int held;
    /**
     * The last stack read from or written to each server slot (SNBT by slot name), for reads where
     * the server cannot answer: a plugin saves the NPC's items when it despawns or unloads.
     */
    private final Map<String, String> last = new ConcurrentHashMap<>();

    protected VNpcInventory(VEntity npc) {
        this.npc = npc;
    }

    /** The inventory of a player NPC; keep it with the NPC's entity object (its own slots live here). */
    public static PlayerInventory create(VEntity npc) {
        try {
            return (VNpcInventory) NEW.invokeExact(npc);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** The server's slot name of a slot, null for one kept here. */
    private String serverSlot(int index) {
        if (index == MAIN_HAND || index == held) {
            return "weapon.mainhand";
        }
        return index >= 36 ? EQUIPMENT[index - 36] : null;
    }

    @Override
    synchronized VItemStack slot(int index) {
        if (index >= getSize() || index < MAIN_HAND) {
            // as Vanilla's inventory: a slot past its end is empty
            return null;
        }
        String name = serverSlot(index);
        if (name == null) {
            return items[index];
        }
        String[] snbt = new String[1];
        if (EntityApi.slot(npc.getUniqueId(), name, snbt) == SoulCore.STATUS_OK) {
            last.put(name, snbt[0]);
        } else if (last.containsKey(name)) {
            snbt[0] = last.get(name);
        } else {
            return null;
        }
        VItemStack v = VItemStack.fromSnbt(snbt[0]);
        return v.isEmpty() ? null : v.mirror(this, index);
    }

    @Override
    synchronized void put(int index, VItemStack stack) {
        if (index >= getSize() || index < MAIN_HAND) {
            // as Paper: reading past the end is empty, writing fails
            throw new ArrayIndexOutOfBoundsException(index);
        }
        String name = serverSlot(index);
        if (name == null) {
            items[index] = stack == null || stack.isEmpty() ? null : stack;
            return;
        }
        String snbt = stack == null ? "{}" : stack.toSnbt();
        Ctx.check(EntityApi.setSlot(npc.getUniqueId(), name, snbt), "PlayerInventory.setItem");
        last.put(name, snbt);
    }

    @Override
    synchronized void putAll(int first, VItemStack[] stacks) {
        NativeBatch.checkStacks(stacks);
        super.putAll(first, stacks);
    }

    @Override
    public HumanEntity getHolder() {
        return npc instanceof HumanEntity h ? h : null;
    }

    @Override
    public org.bukkit.inventory.InventoryHolder getHolder(boolean useSnapshot) {
        return getHolder();
    }

    @Override
    public List<HumanEntity> getViewers() {
        return List.of();
    }

    @Override
    public synchronized int getHeldItemSlot() {
        return held;
    }

    /**
     * Selects another hotbar slot: its stack moves into the NPC's main hand on the server and the
     * one held so far moves here (the server's write first, so a refused write moves nothing).
     */
    @Override
    public synchronized void setHeldItemSlot(int slot) {
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("Slot is not between 0 and 8 inclusive");
        }
        if (slot == held) {
            return;
        }
        VItemStack inHand = slot(MAIN_HAND);
        VItemStack next = items[slot];
        put(MAIN_HAND, next);
        items[slot] = null;
        items[held] = inHand == null ? null : inHand.clone();
        held = slot;
    }
}
