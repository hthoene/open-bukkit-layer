// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static org.openbukkit.Events.str;
import static org.openbukkit.Events.uuid;
import static org.openbukkit.Events.world;

import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.block.CampfireStartEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.block.InventoryBlockStartEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulEvents;

/**
 * Native block container events → Bukkit events: furnaces, campfires and brewing stands
 * starting, campfires finishing, brewing stands taking fuel, hoppers picking up items and
 * looking for containers, crafters crafting.
 */
final class CookEvents {
    private CookEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        // One handler list (InventoryBlockStartEvent's): EventStates.implied adds all three starts.
        m.put(InventoryBlockStartEvent.class, SoulEvents.event.FURNACE_START_SMELT);
        m.put(FurnaceStartSmeltEvent.class, SoulEvents.event.FURNACE_START_SMELT);
        m.put(CampfireStartEvent.class, SoulEvents.event.CAMPFIRE_START);
        m.put(BrewingStartEvent.class, SoulEvents.event.BREWING_START);
        // Its handler list is FurnaceSmeltEvent's too: EventStates.implied adds the furnace one.
        m.put(BlockCookEvent.class, SoulEvents.event.CAMPFIRE_COOK);
        m.put(BrewingStandFuelEvent.class, SoulEvents.event.BREWING_FUEL);
        m.put(InventoryPickupItemEvent.class, SoulEvents.event.INVENTORY_PICKUP_ITEM);
        m.put(HopperInventorySearchEvent.class, SoulEvents.event.HOPPER_SEARCH);
        m.put(CrafterCraftEvent.class, SoulEvents.event.CRAFTER_CRAFT);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SoulEvents.event.FURNACE_START_SMELT,
                    SoulEvents.event.CAMPFIRE_START,
                    SoulEvents.event.BREWING_START -> start(kind, h.reinterpret(SoulEvents.CookStartEvent.SIZE));
            case SoulEvents.event.CAMPFIRE_COOK -> cook(h.reinterpret(SoulEvents.SmeltEvent.SIZE));
            case SoulEvents.event.BREWING_FUEL -> fuel(h.reinterpret(SoulEvents.BrewFuelEvent.SIZE));
            case SoulEvents.event.INVENTORY_PICKUP_ITEM -> pickup(h.reinterpret(SoulEvents.ContainerPickupEvent.SIZE));
            case SoulEvents.event.HOPPER_SEARCH -> search(h.reinterpret(SoulEvents.HopperSearchEvent.SIZE));
            case SoulEvents.event.CRAFTER_CRAFT -> crafter(h.reinterpret(SoulEvents.CrafterCraftEvent.SIZE));
            default -> null;
        };
    }

    private static Recipe recipe(String id) {
        NamespacedKey key = id.isEmpty() ? null : NamespacedKey.fromString(id);
        return key == null ? null : Layer.server.getRecipe(key);
    }

    /** The ticks it takes can be changed; a furnace or campfire whose recipe is unknown fires nothing. */
    private static Events.State start(int kind, MemorySegment e) {
        VWorld w = world(e, SoulEvents.CookStartEvent.world);
        if (w == null || !Events.listens(InventoryBlockStartEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.CookStartEvent.pos));
        ItemStack input = WorldEvents.stack(e, SoulEvents.CookStartEvent.input);
        int ticks = e.get(JAVA_INT, SoulEvents.CookStartEvent.ticks);
        Recipe recipe =
                kind == SoulEvents.event.BREWING_START ? null : recipe(str(e, SoulEvents.CookStartEvent.recipe));
        java.util.function.IntSupplier now;
        Event event;
        if (kind == SoulEvents.event.BREWING_START) {
            BrewingStartEvent brew = new BrewingStartEvent(block, input, ticks);
            now = brew::getBrewingTime;
            event = brew;
        } else if (kind == SoulEvents.event.CAMPFIRE_START && recipe instanceof CampfireRecipe r) {
            CampfireStartEvent camp = new CampfireStartEvent(block, input, r);
            camp.setTotalCookTime(ticks);
            now = camp::getTotalCookTime;
            event = camp;
        } else if (kind == SoulEvents.event.FURNACE_START_SMELT && recipe instanceof CookingRecipe<?> r) {
            FurnaceStartSmeltEvent smelt = new FurnaceStartSmeltEvent(block, input, r, ticks);
            now = smelt::getTotalCookTime;
            event = smelt;
        } else {
            return null;
        }
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SoulEvents.CookStartEvent.ticks, now.getAsInt()));
    }

    private static Events.State cook(MemorySegment e) {
        VWorld w = world(e, SoulEvents.SmeltEvent.world);
        if (w == null || !Events.listens(BlockCookEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.SmeltEvent.pos));
        ItemStack result = WorldEvents.stack(e, SoulEvents.SmeltEvent.result);
        BlockCookEvent event = new BlockCookEvent(block, WorldEvents.stack(e, SoulEvents.SmeltEvent.input), result);
        return EventStates.Fire.of(
                e, event, ContainerEvents.stackBack(e, SoulEvents.SmeltEvent.result, event::getResult, result));
    }

    private static Events.State fuel(MemorySegment e) {
        VWorld w = world(e, SoulEvents.BrewFuelEvent.world);
        if (w == null || !Events.listens(BrewingStandFuelEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.BrewFuelEvent.pos));
        BrewingStandFuelEvent event = new BrewingStandFuelEvent(
                block,
                WorldEvents.stack(e, SoulEvents.BrewFuelEvent.fuel),
                e.get(JAVA_INT, SoulEvents.BrewFuelEvent.power));
        event.setConsuming(e.get(JAVA_INT, SoulEvents.BrewFuelEvent.consume) != 0);
        return EventStates.Fire.of(e, event, () -> {
            e.set(JAVA_INT, SoulEvents.BrewFuelEvent.power, event.getFuelPower());
            e.set(JAVA_INT, SoulEvents.BrewFuelEvent.consume, event.isConsuming() ? 1 : 0);
        });
    }

    private static Events.State pickup(MemorySegment e) {
        VWorld w = world(e, SoulEvents.ContainerPickupEvent.world);
        if (w == null || !Events.listens(InventoryPickupItemEvent.class)) {
            return null;
        }
        UUID cart = uuid(e, SoulEvents.ContainerPickupEvent.minecart);
        Entity minecart = cart.equals(WorldEvents.NIL) ? null : WorldEvents.entity(w, cart, null);
        Inventory inv = ContainerEvents.inventoryAt(w, e, SoulEvents.ContainerPickupEvent.pos, minecart);
        if (inv == null
                || !(WorldEvents.entity(w, uuid(e, SoulEvents.ContainerPickupEvent.entity), "minecraft:item")
                        instanceof Item item)) {
            return null;
        }
        return EventStates.Fire.of(e, new InventoryPickupItemEvent(inv, item));
    }

    /** The block of an inventory of a container block; null for another inventory. */
    private static Block blockOf(Inventory inv, VWorld w) {
        if (inv.getHolder() instanceof BlockInventoryHolder h) {
            return h.getBlock().getWorld() == w ? h.getBlock() : null;
        }
        Location at = inv.getLocation();
        return at != null && at.getWorld() == w && at.getBlock().getState() instanceof Container ? at.getBlock() : null;
    }

    /**
     * {@code setInventory(null)}: no container; the inventory of another container block: that
     * block's. Other inventories (entities, plugins' own) cannot be used: they are ignored.
     */
    private static Events.State search(MemorySegment e) {
        VWorld w = world(e, SoulEvents.HopperSearchEvent.world);
        if (w == null || !Events.listens(HopperInventorySearchEvent.class)) {
            return null;
        }
        int flags = e.get(JAVA_INT, SoulEvents.HopperSearchEvent.flags);
        Block hopper = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.HopperSearchEvent.pos));
        Block searched = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.HopperSearchEvent.search));
        Inventory found = (flags & SoulEvents.hopper_search.FOUND) != 0 && searched.getState() instanceof Container c
                ? c.getInventory()
                : null;
        var type = (flags & SoulEvents.hopper_search.DESTINATION) != 0
                ? HopperInventorySearchEvent.ContainerType.DESTINATION
                : HopperInventorySearchEvent.ContainerType.SOURCE;
        HopperInventorySearchEvent event = new HopperInventorySearchEvent(found, type, hopper, searched);
        Inventory[] last = {found};
        return EventStates.Fire.of(e, event, () -> {
            Inventory now = event.getInventory();
            if (now == last[0]) {
                return;
            }
            last[0] = now;
            int f = e.get(JAVA_INT, SoulEvents.HopperSearchEvent.flags);
            if (now == null) {
                e.set(JAVA_INT, SoulEvents.HopperSearchEvent.flags, f & ~SoulEvents.hopper_search.FOUND);
                return;
            }
            Block b = blockOf(now, w);
            if (b != null) {
                long p = SoulEvents.HopperSearchEvent.search;
                e.set(JAVA_INT, p + SoulCore.BlockPos.x, b.getX());
                e.set(JAVA_INT, p + SoulCore.BlockPos.y, b.getY());
                e.set(JAVA_INT, p + SoulCore.BlockPos.z, b.getZ());
                e.set(JAVA_INT, SoulEvents.HopperSearchEvent.flags, f | SoulEvents.hopper_search.FOUND);
            }
        });
    }

    /** The result can be changed; a crafter whose recipe is unknown fires nothing. */
    private static Events.State crafter(MemorySegment e) {
        VWorld w = world(e, SoulEvents.CrafterCraftEvent.world);
        if (w == null
                || !Events.listens(CrafterCraftEvent.class)
                || !(recipe(str(e, SoulEvents.CrafterCraftEvent.recipe)) instanceof CraftingRecipe recipe)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.CrafterCraftEvent.pos));
        ItemStack result = WorldEvents.stack(e, SoulEvents.CrafterCraftEvent.result);
        CrafterCraftEvent event = new CrafterCraftEvent(block, recipe, result);
        return EventStates.Fire.of(
                e, event, ContainerEvents.stackBack(e, SoulEvents.CrafterCraftEvent.result, event::getResult, result));
    }
}
