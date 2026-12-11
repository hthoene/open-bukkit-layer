// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.util.List;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * A player's inventory in Bukkit's slot order (0–8 hotbar, 9–35 main, 36–39 boots to helmet, 40
 * off hand, 41 body, 42 saddle: Vanilla's {@code Inventory.EQUIPMENT_SLOT_MAPPING}); every slot
 * is read from and written to the server ({@code /item} slot names).
 */
public abstract class VPlayerInventory extends VInventory
        implements PlayerInventory, org.bukkit.inventory.EntityEquipment {
    private static final MethodHandle NEW = Impl.constructor(VPlayerInventory.class, VPlayer.class);
    private static final String[] SLOTS = new String[43];
    /** The slot number of the selected hotbar slot ({@code weapon.mainhand}) for mirrors. */
    static final int MAIN_HAND = -1;

    static {
        for (int i = 0; i < 36; i++) {
            SLOTS[i] = "container." + i;
        }
        SLOTS[36] = "armor.feet";
        SLOTS[37] = "armor.legs";
        SLOTS[38] = "armor.chest";
        SLOTS[39] = "armor.head";
        SLOTS[40] = "weapon.offhand";
        SLOTS[41] = "armor.body";
        SLOTS[42] = "saddle";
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
    int storageSize() {
        return 36;
    }

    @Override
    public int getSize() {
        return 43;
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
        // Other players cannot open a player's inventory on Soulshale.
        return List.of(player);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.PLAYER;
    }

    private ItemStack orAir(VItemStack v) {
        return v == null ? VItemStack.empty() : v;
    }

    @Override
    public ItemStack[] getArmorContents() {
        return new ItemStack[] {getItem(36), getItem(37), getItem(38), getItem(39)};
    }

    @Override
    public void setArmorContents(ItemStack[] items) {
        for (int i = 0; i < 4; i++) {
            setItem(36 + i, items != null && i < items.length ? items[i] : null);
        }
    }

    @Override
    public ItemStack[] getExtraContents() {
        return new ItemStack[] {getItem(40), getItem(41), getItem(42)};
    }

    @Override
    public void setExtraContents(ItemStack[] items) {
        for (int i = 0; i < 3; i++) {
            setItem(40 + i, items != null && i < items.length ? items[i] : null);
        }
    }

    @Override
    public ItemStack getHelmet() {
        return orAir(slot(39));
    }

    @Override
    public ItemStack getChestplate() {
        return orAir(slot(38));
    }

    @Override
    public ItemStack getLeggings() {
        return orAir(slot(37));
    }

    @Override
    public ItemStack getBoots() {
        return orAir(slot(36));
    }

    @Override
    public void setHelmet(ItemStack item) {
        setItem(39, item);
    }

    @Override
    public void setChestplate(ItemStack item) {
        setItem(38, item);
    }

    @Override
    public void setLeggings(ItemStack item) {
        setItem(37, item);
    }

    @Override
    public void setBoots(ItemStack item) {
        setItem(36, item);
    }

    private static int index(EquipmentSlot slot) {
        return switch (slot) {
            case FEET -> 36;
            case LEGS -> 37;
            case CHEST -> 38;
            case HEAD -> 39;
            case OFF_HAND -> 40;
            case BODY -> 41;
            case SADDLE -> 42;
            default -> -1;
        };
    }

    @Override
    public void setItem(EquipmentSlot slot, ItemStack item) {
        if (slot == EquipmentSlot.HAND) {
            setItemInMainHand(item);
        } else if (index(slot) >= 0) {
            setItem(index(slot), item);
        } else {
            throw new IllegalArgumentException("Not a player slot: " + slot);
        }
    }

    // ----- EntityEquipment (as CraftBukkit, a player's equipment is its inventory)

    @Override
    public void setItem(EquipmentSlot slot, ItemStack item, boolean silent) {
        setItem(slot, item);
    }

    @Override
    public void setItemInMainHand(ItemStack item, boolean silent) {
        setItemInMainHand(item);
    }

    @Override
    public void setItemInOffHand(ItemStack item, boolean silent) {
        setItemInOffHand(item);
    }

    @Override
    public void setHelmet(ItemStack item, boolean silent) {
        setHelmet(item);
    }

    @Override
    public void setChestplate(ItemStack item, boolean silent) {
        setChestplate(item);
    }

    @Override
    public void setLeggings(ItemStack item, boolean silent) {
        setLeggings(item);
    }

    @Override
    public void setBoots(ItemStack item, boolean silent) {
        setBoots(item);
    }

    /** A player always drops its items. */
    @Override
    public float getDropChance(EquipmentSlot slot) {
        return 1.0f;
    }

    @Override
    public void setDropChance(EquipmentSlot slot, float chance) {
        throw new IllegalArgumentException("Cannot set drop chance for non-Mob entity");
    }

    @Override
    public float getItemInHandDropChance() {
        return 1.0f;
    }

    @Override
    public void setItemInHandDropChance(float chance) {
        setDropChance(EquipmentSlot.HAND, chance);
    }

    @Override
    public float getItemInMainHandDropChance() {
        return 1.0f;
    }

    @Override
    public void setItemInMainHandDropChance(float chance) {
        setDropChance(EquipmentSlot.HAND, chance);
    }

    @Override
    public float getItemInOffHandDropChance() {
        return 1.0f;
    }

    @Override
    public void setItemInOffHandDropChance(float chance) {
        setDropChance(EquipmentSlot.OFF_HAND, chance);
    }

    @Override
    public float getHelmetDropChance() {
        return 1.0f;
    }

    @Override
    public void setHelmetDropChance(float chance) {
        setDropChance(EquipmentSlot.HEAD, chance);
    }

    @Override
    public float getChestplateDropChance() {
        return 1.0f;
    }

    @Override
    public void setChestplateDropChance(float chance) {
        setDropChance(EquipmentSlot.CHEST, chance);
    }

    @Override
    public float getLeggingsDropChance() {
        return 1.0f;
    }

    @Override
    public void setLeggingsDropChance(float chance) {
        setDropChance(EquipmentSlot.LEGS, chance);
    }

    @Override
    public float getBootsDropChance() {
        return 1.0f;
    }

    @Override
    public void setBootsDropChance(float chance) {
        setDropChance(EquipmentSlot.FEET, chance);
    }

    @Override
    public ItemStack getItem(EquipmentSlot slot) {
        if (slot == EquipmentSlot.HAND) {
            return getItemInMainHand();
        }
        if (index(slot) < 0) {
            throw new IllegalArgumentException("Not a player slot: " + slot);
        }
        return orAir(slot(index(slot)));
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
    public ItemStack getItemInMainHand() {
        return orAir(read(MAIN_HAND));
    }

    @Override
    public void setItemInMainHand(ItemStack item) {
        write(name(MAIN_HAND), item == null || item.isEmpty() ? null : VItemStack.of(item));
    }

    @Override
    public ItemStack getItemInOffHand() {
        return orAir(slot(40));
    }

    @Override
    public void setItemInOffHand(ItemStack item) {
        setItem(40, item);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemStack getItemInHand() {
        return getItemInMainHand();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setItemInHand(ItemStack stack) {
        setItemInMainHand(stack);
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
