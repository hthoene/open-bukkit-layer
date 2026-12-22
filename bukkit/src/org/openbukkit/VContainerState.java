// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;

/**
 * The state of a container block (chest, barrel, shulker box, dispenser, dropper, hopper,
 * crafter): its inventory, name and lock, and what the kinds add (a hopper's cooldown, a
 * crafter's disabled slots, a shulker box's colour, a chest's other half).
 */
public abstract class VContainerState extends VTileState implements Container {
    /** The block entity's kind, e.g. {@code minecraft:chest}. */
    String kind;

    protected VContainerState(VWorld world, int x, int y, int z, int state) {
        super(world, x, y, z, state);
    }

    @Override
    public Inventory getInventory() {
        return VBlockInventory.create(this, kind, isPlaced());
    }

    @Override
    public Inventory getSnapshotInventory() {
        return VBlockInventory.create(this, kind, false);
    }

    // ----- Lootable (Paper's LootableBlockInventory of the kinds that are one)

    /** The loot table the container is filled from when it is first opened, null for none. */
    public org.bukkit.loot.LootTable getLootTable() {
        NamespacedKey key = get("LootTable") instanceof String s ? NamespacedKey.fromString(s) : null;
        return key == null ? null : new VLootTable(key);
    }

    /** Null: none (a value that is no table name, as Vanilla reads {@code LootTable}). */
    public void setLootTable(org.bukkit.loot.LootTable table) {
        if (table != null) {
            put("LootTable", table.getKey().toString());
        } else if (get("LootTable") != null) {
            put("LootTable", (byte) 0);
        }
    }

    public void setLootTable(org.bukkit.loot.LootTable table, long seed) {
        setLootTable(table);
        setSeed(seed);
    }

    public void setSeed(long seed) {
        put("LootTableSeed", seed);
    }

    public long getSeed() {
        return get("LootTableSeed") instanceof Number n ? n.longValue() : 0;
    }

    /** Soulshale refills no lootable container (Paper's replenishable lootables are off). */
    public boolean isRefillEnabled() {
        return false;
    }

    public boolean hasBeenFilled() {
        return getLastFilled() != -1;
    }

    /** The plugins' looting and refill records, kept with the block entity (under a {@code Bukkit.} key). */
    private static final String LOOTABLE = "Bukkit.OpenBukkitLootable";

    @SuppressWarnings("unchecked")
    private Map<String, Object> lootable() {
        return get(LOOTABLE) instanceof Map<?, ?> m
                ? new java.util.LinkedHashMap<>((Map<String, Object>) m)
                : new java.util.LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> looted() {
        return lootable().get("looted") instanceof Map<?, ?> m
                ? new java.util.LinkedHashMap<>((Map<String, Object>) m)
                : new java.util.LinkedHashMap<>();
    }

    private long lootableLong(String key) {
        return lootable().get(key) instanceof Number n ? n.longValue() : -1;
    }

    public boolean hasPlayerLooted(java.util.UUID player) {
        return getLastLooted(player) != null;
    }

    /** Paper's default {@code restrict-player-reloot}: a player loots a container once. */
    public boolean canPlayerLoot(java.util.UUID player) {
        return getLastLooted(player) == null;
    }

    public Long getLastLooted(java.util.UUID player) {
        return looted().get(String.valueOf(player)) instanceof Number n ? n.longValue() : null;
    }

    public boolean setHasPlayerLooted(java.util.UUID player, boolean looted) {
        Map<String, Object> players = looted();
        String id = String.valueOf(player);
        boolean before = players.containsKey(id);
        if (looted) {
            players.put(id, System.currentTimeMillis());
        } else {
            players.remove(id);
        }
        Map<String, Object> data = lootable();
        data.put("looted", players);
        put(LOOTABLE, data);
        return before;
    }

    public boolean hasPendingRefill() {
        long next = getNextRefill();
        return next != -1 && next > getLastFilled();
    }

    public long getLastFilled() {
        return lootableLong("lastFilled");
    }

    public long getNextRefill() {
        return lootableLong("nextRefill");
    }

    public long setNextRefill(long refillAt) {
        long before = getNextRefill();
        Map<String, Object> data = lootable();
        data.put("nextRefill", refillAt < 0 ? -1L : refillAt);
        put(LOOTABLE, data);
        return before;
    }

    // ----- Chest

    /** This chest's own inventory (one half of a double chest). */
    public Inventory getBlockInventory() {
        return VBlockInventory.create(this, kind, isPlaced());
    }

    /** The other half of a double chest, null for a single chest. */
    private VContainerState otherHalf() {
        if (!isPlaced()
                || !(getBlockData() instanceof org.bukkit.block.data.type.Chest c)
                || c.getType() == org.bukkit.block.data.type.Chest.Type.SINGLE) {
            return null;
        }
        BlockFace f = c.getFacing();
        BlockFace side = c.getType() == org.bukkit.block.data.type.Chest.Type.LEFT
                ? clockwise(f)
                : clockwise(clockwise(clockwise(f)));
        return world.getBlockAt(x + side.getModX(), y, z + side.getModZ()).getState(isSnapshot())
                                instanceof VContainerState o
                        && o.getBlockData() instanceof org.bukkit.block.data.type.Chest oc
                        && oc.getType() != c.getType()
                ? o
                : null;
    }

    private static BlockFace clockwise(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    /** A chest's inventory: both halves of a double chest (the right-type half first, as Vanilla shows it). */
    Inventory chestInventory() {
        VContainerState other = otherHalf();
        if (other == null) {
            return getBlockInventory();
        }
        boolean right = ((org.bukkit.block.data.type.Chest) getBlockData()).getType()
                == org.bukkit.block.data.type.Chest.Type.RIGHT;
        VBlockInventory self = (VBlockInventory) getBlockInventory();
        VBlockInventory that = (VBlockInventory) other.getBlockInventory();
        return VDoubleChest.create(right ? self : that, right ? that : self);
    }

    // ----- Hopper

    public int getTransferCooldown() {
        return getInt("TransferCooldown", -1);
    }

    public void setTransferCooldown(int cooldown) {
        if (cooldown < 0) {
            throw new IllegalArgumentException("Hopper transfer cooldown cannot be negative");
        }
        put("TransferCooldown", cooldown);
    }

    // ----- Crafter

    public int getCraftingTicks() {
        return getInt("crafting_ticks_remaining", 0);
    }

    public void setCraftingTicks(int ticks) {
        put("crafting_ticks_remaining", ticks);
    }

    private List<Integer> disabledSlots() {
        List<Integer> out = new ArrayList<>();
        if (get("disabled_slots") instanceof int[] a) {
            for (int i : a) {
                out.add(i);
            }
        }
        return out;
    }

    public boolean isSlotDisabled(int slot) {
        return disabledSlots().contains(slot);
    }

    public void setSlotDisabled(int slot, boolean disabled) {
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("Invalid slot index " + slot + " for Crafter");
        }
        List<Integer> slots = disabledSlots();
        slots.remove(Integer.valueOf(slot));
        if (disabled) {
            slots.add(slot);
        }
        put(
                "disabled_slots",
                slots.stream().sorted().mapToInt(Integer::intValue).toArray());
    }

    public boolean isTriggered() {
        return getInt("triggered", 0) != 0;
    }

    public void setTriggered(boolean triggered) {
        put("triggered", triggered ? 1 : 0);
    }

    // ----- Shulker box

    /** The colour of the box's type, null for the undyed one. */
    public DyeColor getColor() {
        String name = getType().name();
        return name.endsWith("_SHULKER_BOX")
                ? DyeColor.valueOf(name.substring(0, name.length() - "_SHULKER_BOX".length()))
                : null;
    }

    /** A chest: its inventory is both halves of a double chest. */
    public abstract static class VChest extends VContainerState implements org.bukkit.block.Chest, VLidded {
        protected VChest(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        /** {@code ChestBlock.isChestBlockedAt}: a block or a sitting cat above the chest (or its other half). */
        @Override
        public boolean isBlocked() {
            return isPlaced()
                    && NativeProps.blockNumber(
                                    this, org.openbukkit.abi.SoulBlocks.BLOCK_PROP_CHEST_BLOCKED, "Chest.isBlocked")
                            != 0;
        }

        @Override
        public Inventory getInventory() {
            return chestInventory();
        }
    }

    /** A furnace, blast furnace or smoker. */
    public abstract static class VFurnace extends VContainerState implements org.bukkit.block.Furnace {
        protected VFurnace(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        @Override
        public org.bukkit.inventory.FurnaceInventory getInventory() {
            return (org.bukkit.inventory.FurnaceInventory) super.getInventory();
        }

        @Override
        public org.bukkit.inventory.FurnaceInventory getSnapshotInventory() {
            return (org.bukkit.inventory.FurnaceInventory) super.getSnapshotInventory();
        }

        @Override
        public short getBurnTime() {
            return (short) getInt("lit_time_remaining", 0);
        }

        @Override
        public void setBurnTime(short time) {
            put("lit_time_remaining", time);
            if (getBlockData() instanceof org.bukkit.block.data.Lightable l) {
                l.setLit(time > 0);
                setBlockData(l);
            }
        }

        @Override
        public short getCookTime() {
            return (short) getInt("cooking_time_spent", 0);
        }

        @Override
        public void setCookTime(short time) {
            put("cooking_time_spent", time);
        }

        @Override
        public int getCookTimeTotal() {
            return getInt("cooking_total_time", 0);
        }

        @Override
        public void setCookTimeTotal(int time) {
            put("cooking_total_time", (short) time);
        }

        private Map<?, ?> recipesUsed() {
            return get("RecipesUsed") instanceof Map<?, ?> m ? m : Map.of();
        }

        @Override
        public int getRecipeUsedCount(NamespacedKey key) {
            return recipesUsed().get(key.toString()) instanceof Number n ? n.intValue() : 0;
        }

        @Override
        public boolean hasRecipeUsedCount(NamespacedKey key) {
            return recipesUsed().containsKey(key.toString());
        }

        @Override
        public Map<org.bukkit.inventory.CookingRecipe<?>, Integer> getRecipesUsed() {
            Map<org.bukkit.inventory.CookingRecipe<?>, Integer> used = new java.util.LinkedHashMap<>();
            recipesUsed().forEach((k, v) -> {
                NamespacedKey key = NamespacedKey.fromString(String.valueOf(k));
                if (key != null
                        && v instanceof Number n
                        && org.bukkit.Bukkit.getRecipe(key) instanceof org.bukkit.inventory.CookingRecipe<?> r) {
                    used.put(r, n.intValue());
                }
            });
            return java.util.Collections.unmodifiableMap(used);
        }

        @Override
        public void setRecipeUsedCount(org.bukkit.inventory.CookingRecipe<?> recipe, int count) {
            Map<String, Object> used = new java.util.LinkedHashMap<>();
            recipesUsed().forEach((k, v) -> used.put(String.valueOf(k), v));
            if (count > 0) {
                used.put(recipe.getKey().toString(), count);
            } else {
                used.remove(recipe.getKey().toString());
            }
            putRecipesUsed(used);
        }

        @Override
        public void setRecipesUsed(Map<org.bukkit.inventory.CookingRecipe<?>, Integer> recipes) {
            Map<String, Object> used = new java.util.LinkedHashMap<>();
            recipes.forEach((r, n) -> {
                if (n != null && n > 0) {
                    used.put(r.getKey().toString(), n);
                }
            });
            putRecipesUsed(used);
        }

        /** Writes the used recipes; a merge into the block entity cannot drop a recipe it has. */
        private void putRecipesUsed(Map<String, Object> used) {
            Map<?, ?> stored = recipesUsed();
            for (Object k : stored.keySet()) {
                if (!used.containsKey(String.valueOf(k)) && isPlaced()) {
                    throw new UnsupportedOperationException(
                            "Open Bukkit Layer: removing a used recipe from a furnace is not implemented yet");
                }
            }
            put("RecipesUsed", used);
        }
    }

    /** A brewing stand. */
    public abstract static class VBrewingStand extends VContainerState implements org.bukkit.block.BrewingStand {
        protected VBrewingStand(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        @Override
        public org.bukkit.inventory.BrewerInventory getInventory() {
            return (org.bukkit.inventory.BrewerInventory) super.getInventory();
        }

        @Override
        public org.bukkit.inventory.BrewerInventory getSnapshotInventory() {
            return (org.bukkit.inventory.BrewerInventory) super.getSnapshotInventory();
        }

        @Override
        public int getBrewingTime() {
            return getInt("BrewTime", 0);
        }

        @Override
        public void setBrewingTime(int time) {
            put("BrewTime", (short) time);
        }

        @Override
        public int getFuelLevel() {
            return getInt("Fuel", 0);
        }

        @Override
        public void setFuelLevel(int level) {
            put("Fuel", (byte) level);
        }
    }

    /** Both halves of a double chest as one inventory: the left side's 27 slots, then the right side's. */
    public abstract static class VDoubleChest extends VInventory implements DoubleChestInventory {
        private final VBlockInventory left;
        private final VBlockInventory right;

        protected VDoubleChest(VBlockInventory left, VBlockInventory right) {
            this.left = left;
            this.right = right;
        }

        static VDoubleChest create(VBlockInventory left, VBlockInventory right) {
            try {
                return Impl.of(VDoubleChest.class)
                        .getDeclaredConstructor(VBlockInventory.class, VBlockInventory.class)
                        .newInstance(left, right);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        VItemStack slot(int index) {
            return index < left.getSize() ? left.slot(index) : right.slot(index - left.getSize());
        }

        @Override
        void put(int index, VItemStack stack) {
            if (index < left.getSize()) {
                left.put(index, stack);
            } else {
                right.put(index - left.getSize(), stack);
            }
        }

        @Override
        void putAll(int first, VItemStack[] stacks) {
            NativeBatch.checkStacks(stacks);
            int split = Math.clamp(left.getSize() - first, 0, stacks.length);
            left.putAll(first, java.util.Arrays.copyOfRange(stacks, 0, split));
            right.putAll(first + split - left.getSize(), java.util.Arrays.copyOfRange(stacks, split, stacks.length));
        }

        @Override
        public org.bukkit.inventory.ItemStack[] getContents() {
            org.bukkit.inventory.ItemStack[] a = left.getContents();
            org.bukkit.inventory.ItemStack[] b = right.getContents();
            org.bukkit.inventory.ItemStack[] out = java.util.Arrays.copyOf(a, a.length + b.length);
            System.arraycopy(b, 0, out, a.length, b.length);
            return out;
        }

        @Override
        public Inventory getLeftSide() {
            return left;
        }

        @Override
        public Inventory getRightSide() {
            return right;
        }

        @Override
        public DoubleChest getHolder() {
            return new DoubleChest(this);
        }

        @Override
        public int getSize() {
            return left.getSize() + right.getSize();
        }

        @Override
        public List<HumanEntity> getViewers() {
            return VBlockInventory.viewers(this);
        }

        @Override
        public InventoryType getType() {
            return InventoryType.CHEST;
        }

        @Override
        public Location getLocation() {
            return new Location(
                    left.world, (left.x + right.x) / 2.0 + 0.5, left.y + 0.5, (left.z + right.z) / 2.0 + 0.5);
        }
    }
}
