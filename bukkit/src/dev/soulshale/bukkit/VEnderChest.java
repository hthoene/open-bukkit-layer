// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import dev.soulshale.jvm.abi.Host;
import java.lang.invoke.MethodHandle;
import java.util.List;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;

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
        var s = Native.scratch();
        if (Host.entity_item_get(Ctx.current(), player.worldId(), s.uuid(player.getUniqueId()), s.str("enderchest." + index),
                Native.sink(s)) != Abi.status.OK) {
            return null;
        }
        VItemStack v = VItemStack.fromSnbt(Native.sunk());
        return v.isEmpty() ? null : v;
    }

    @Override
    void put(int index, VItemStack stack) {
        var s = Native.scratch();
        Ctx.check(Host.entity_item_set(Ctx.current(), player.worldId(), s.uuid(player.getUniqueId()), s.str("enderchest." + index),
                s.str(stack == null ? "{}" : stack.toSnbt())), "Inventory.setItem");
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
        return List.of();
    }

    @Override
    public InventoryType getType() {
        return InventoryType.ENDER_CHEST;
    }
}
