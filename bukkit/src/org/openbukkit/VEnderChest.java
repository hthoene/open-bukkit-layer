// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.util.List;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/** A player's ender chest: 27 slots read from and written to the server ({@code enderchest.<n>}). */
public abstract class VEnderChest extends VInventory {
    private static final MethodHandle NEW = Impl.constructor(VEnderChest.class, VPlayer.class);

    private final VPlayer player;

    protected VEnderChest(VPlayer player) {
        this.player = player;
    }

    static VEnderChest create(VPlayer player) {
        try {
            return (VEnderChest) NEW.invokeExact(player);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    VItemStack slot(int index) {
        player.requireSession();
        String[] snbt = new String[1];
        MenuStates.checkInventory(
                EntityApi.slot(player.getUniqueId(), "enderchest." + index, snbt), "EnderChest.getItem");
        VItemStack v = VItemStack.fromSnbt(snbt[0]);
        return v.isEmpty() ? null : v.mirror(this, index);
    }

    @Override
    void put(int index, VItemStack stack) {
        player.requireSession();
        MenuStates.checkInventory(
                EntityApi.setSlot(player.getUniqueId(), "enderchest." + index, stack == null ? "{}" : stack.toSnbt()),
                "Inventory.setItem");
    }

    @Override
    public int getSize() {
        return 27;
    }

    @Override
    public InventoryHolder getHolder() {
        return player;
    }

    @Override
    public InventoryHolder getHolder(boolean useSnapshot) {
        return player;
    }

    @Override
    public List<HumanEntity> getViewers() {
        List<HumanEntity> viewers = new java.util.ArrayList<>();
        for (VPlayer p : Layer.server.players.values())
            if (p.openView != null && p.openView.top == this) viewers.add(p);
        return viewers;
    }

    @Override
    public InventoryType getType() {
        return InventoryType.ENDER_CHEST;
    }
}
