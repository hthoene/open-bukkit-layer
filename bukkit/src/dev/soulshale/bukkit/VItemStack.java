// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * The server side of a Bukkit {@link ItemStack} (Paper's API stacks delegate to one): an item type,
 * a count and its components ({@link VItemMeta}). Read from and written to the server as SNBT
 * ({@code {id:"minecraft:stone",count:3,components:{...}}}).
 *
 * <p>This class names no Mojang type, so it works without NMS mode. In NMS mode every stack is its
 * subclass {@link org.bukkit.craftbukkit.inventory.CraftItemStack}, which also has Mojang's stack
 * ({@code handle}): every public method first reads back what a plugin changed there ({@link
 * #pull}) and every change writes through ({@link #push}).
 */
public class VItemStack extends ItemStack {
    private Material type;
    private int amount;
    /** Its components, null for none. */
    private VItemMeta meta;
    /** NMS mode: what {@code handle} was when the layer last read or wrote it. */
    Object handleSeen;
    /** The slots whose stack this one mirrors (as Paper's {@code CraftItemStack} mirrors), null for a copy. */
    private Slots owner;
    private int ownerSlot;
    /** The mirrored slot's stack ({@link #rawSnbt}) before this stack's first change since it was last written. */
    private String before;

    /**
     * Slots of a server inventory whose stacks the layer hands out as mirrors: a change of such a
     * stack writes through into its slot, as with Paper's {@code CraftItemStack.asCraftMirror}.
     */
    interface Slots {
        /**
         * Writes a mirror's change into its slot when the slot still holds the stack the mirror
         * held before the change ({@code before}); otherwise the mirror is detached, as a Paper
         * mirror whose stack left the slot. Returns the slot's stack afterwards ({@link
         * #rawSnbt}), null for a detached mirror.
         */
        String writeBack(int slot, VItemStack stack, String before);

        /** The {@link #rawSnbt} form of a slot's stack, {@code {}} for an empty one. */
        static String raw(VItemStack stack) {
            return stack == null || stack.isEmpty() ? "{}" : stack.rawSnbt();
        }
    }

    protected VItemStack(Material type, int amount) {
        this.type = type == null ? Material.AIR : type;
        this.amount = this.type.isAir() ? 0 : amount;
    }

    /** A new stack: a {@code CraftItemStack} once Mojang's classes are attached (NMS mode). */
    private static VItemStack create(Material type, int amount) {
        return NmsMode.attached() ? NmsMode.craftStack(type, amount) : new VItemStack(type, amount);
    }

    /** NMS mode: whether this stack has Mojang's stack ({@code CraftItemStack} overrides it). */
    protected boolean hasHandle() {
        return false;
    }

    /** The empty stack. */
    public static VItemStack empty() {
        return create(Material.AIR, 0).attach();
    }

    /** A stack of the given type and count. */
    public static VItemStack of(Material type, int amount) {
        return create(type, amount).attach();
    }

    /** NMS mode: gives a new stack its Mojang stack. */
    private VItemStack attach() {
        if (NmsMode.running()) {
            NmsMode.attach(this);
        }
        return this;
    }

    /** NMS mode: reads back what a plugin changed in Mojang's stack. */
    private void pull() {
        if (hasHandle()) {
            NmsMode.pull(this);
        }
    }

    /** NMS mode: writes a change through the Bukkit API into Mojang's stack; a mirror writes it into its slot. */
    private void push() {
        if (hasHandle()) {
            NmsMode.push(this);
        }
        writeBack();
    }

    /** Makes this stack a mirror of a slot (Paper's {@code CraftItemStack} mirror): its changes write through. */
    VItemStack mirror(Slots slots, int slot) {
        if (owner != slots || ownerSlot != slot) {
            owner = slots;
            ownerSlot = slot;
            before = null;
        }
        return this;
    }

    /** A mirror: notes the slot's stack before a change (this stack as it was read or last written). */
    private void beforeChange() {
        if (owner != null && before == null) {
            before = rawSnbt();
        }
    }

    private void writeBack() {
        if (owner != null) {
            before = owner.writeBack(ownerSlot, this, before);
            if (before == null) {
                owner = null;
            }
        }
    }

    /** NMS mode: this stack's state as SNBT, without reading Mojang's stack first. */
    String rawSnbt() {
        return snbtOf(type, amount, meta);
    }

    /** NMS mode: this stack's state from SNBT (what Mojang's stack holds). */
    void load(String snbt) {
        VItemStack v = parse(snbt);
        type = v.type;
        amount = v.amount;
        meta = v.meta;
    }

    /** Whether this stack has components (NMS mode: a plain stack is made without SNBT). */
    boolean plain() {
        return meta == null || meta.isEmpty();
    }

    /** The server form of any stack (an API stack is copied). */
    public static VItemStack of(ItemStack stack) {
        if (stack == null) {
            return empty();
        }
        if (stack instanceof VItemStack v) {
            return v;
        }
        VItemStack v = create(stack.getType(), stack.getAmount());
        if (stack.hasItemMeta()) {
            v.setItemMeta(stack.getItemMeta());
        }
        return v.attach();
    }

    /** A stack read from SNBT ({@code {}} or malformed text: the empty stack). */
    public static VItemStack fromSnbt(String snbt) {
        return parse(snbt).attach();
    }

    @SuppressWarnings("unchecked")
    private static VItemStack parse(String snbt) {
        Map<String, Object> m = Snbt.compound(snbt);
        if (!(m.get("id") instanceof String id)) {
            return empty();
        }
        NamespacedKey key = NamespacedKey.fromString(id);
        Material type = key == null ? null : Material.getMaterial(key.getKey().toUpperCase(Locale.ROOT));
        int count = m.get("count") instanceof Number n ? n.intValue() : m.get("Count") instanceof Number n2 ? n2.intValue() : 1;
        VItemStack v = create(type == null ? Material.AIR : type, count);
        if (m.get("components") instanceof Map<?, ?> c && !c.isEmpty() && !v.type.isAir()) {
            v.meta = VItemMeta.fromComponents(v.type, (Map<String, Object>) c);
        }
        return v;
    }

    /** The SNBT of a stack, {@code {}} for an empty one. */
    public static String snbt(ItemStack stack) {
        return stack == null ? "{}" : of(stack).toSnbt();
    }

    /** This stack as SNBT. */
    public String toSnbt() {
        pull();
        return snbtOf(type, amount, meta);
    }

    private static String snbtOf(Material type, int amount, VItemMeta meta) {
        if (type.isAir() || amount <= 0) {
            return "{}";
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", type.getKey().toString());
        m.put("count", amount);
        if (meta != null) {
            Map<String, Object> c = meta.toComponents();
            if (!c.isEmpty()) {
                m.put("components", c);
            }
        }
        return Snbt.write(m);
    }

    @Override
    public Material getType() {
        pull();
        return type;
    }

    @Override
    public void setType(Material type) {
        pull();
        beforeChange();
        this.type = type == null ? Material.AIR : type.isLegacy() ? LegacyMaterials.modern(type, 0, true) : type;
        if (meta != null) {
            VItemMeta m = VItemMeta.create(this.type);
            m.copyFrom(meta);
            meta = m;
        }
        push();
    }

    @Override
    public ItemStack withType(Material type) {
        VItemStack v = clone();
        v.setType(type);
        return v;
    }

    @Override
    public int getAmount() {
        pull();
        return amount;
    }

    @Override
    public void setAmount(int amount) {
        pull();
        beforeChange();
        this.amount = amount;
        if (hasHandle()) {
            NmsMode.pushAmount(this, amount);
        }
        writeBack();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setDurability(short durability) {
        ItemMeta m = getItemMeta();
        if (m instanceof VItemMeta v) {
            v.setDamage(durability);
            setItemMeta(v);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public short getDurability() {
        pull();
        return meta == null ? 0 : (short) meta.getDamage();
    }

    @Override
    public int getMaxStackSize() {
        pull();
        if (meta != null && meta.maxStack != null) {
            return meta.maxStack;
        }
        return type.isItem() ? type.getMaxStackSize() : 64;
    }

    @Override
    public boolean isEmpty() {
        pull();
        return type.isAir() || amount <= 0;
    }

    // ----- Meta

    @Override
    public ItemMeta getItemMeta() {
        pull();
        if (type.isAir()) {
            return null;
        }
        return meta == null ? VItemMeta.create(type) : meta.clone();
    }

    @Override
    public boolean hasItemMeta() {
        pull();
        return meta != null && !meta.isEmpty();
    }

    @Override
    public boolean setItemMeta(ItemMeta itemMeta) {
        pull();
        if (itemMeta != null && !(itemMeta instanceof VItemMeta)) {
            return false;
        }
        beforeChange();
        if (itemMeta == null) {
            meta = null;
            push();
            return true;
        }
        if (!(itemMeta instanceof VItemMeta v)) {
            return false;
        }
        VItemMeta m = VItemMeta.create(type);
        m.copyFrom(v);
        meta = m;
        push();
        return true;
    }

    @Override
    public io.papermc.paper.persistence.PersistentDataContainerView getPersistentDataContainer() {
        pull();
        return meta == null ? new VPersistentData() : meta.data.copy();
    }

    @Override
    public boolean editPersistentDataContainer(Consumer<PersistentDataContainer> consumer) {
        if (type.isAir()) {
            return false;
        }
        VItemMeta m = (VItemMeta) getItemMeta();
        consumer.accept(m.data);
        beforeChange();
        meta = m;
        push();
        return true;
    }

    @Override
    public boolean containsEnchantment(Enchantment enchant) {
        pull();
        return meta != null && meta.hasEnchant(enchant);
    }

    @Override
    public int getEnchantmentLevel(Enchantment enchant) {
        pull();
        return meta == null ? 0 : meta.getEnchantLevel(enchant);
    }

    @Override
    public Map<Enchantment, Integer> getEnchantments() {
        pull();
        return meta == null ? Map.of() : meta.getEnchants();
    }

    @Override
    public void addUnsafeEnchantment(Enchantment enchant, int level) {
        VItemMeta m = (VItemMeta) getItemMeta();
        if (m != null) {
            m.addEnchant(enchant, level, true);
            beforeChange();
            meta = m;
            push();
        }
    }

    @Override
    public int removeEnchantment(Enchantment enchant) {
        pull();
        if (meta == null) {
            return 0;
        }
        int level = meta.getEnchantLevel(enchant);
        beforeChange();
        meta.removeEnchant(enchant);
        push();
        return level;
    }

    @Override
    public void removeEnchantments() {
        pull();
        if (meta != null) {
            beforeChange();
            meta.removeEnchantments();
            push();
        }
    }

    // ----- Paper's data components: the stack's own components (its patch), as VComponents converts them

    private Map<String, Object> components() {
        pull();
        return meta == null ? new LinkedHashMap<>() : meta.toComponents();
    }

    private void components(Map<String, Object> c) {
        beforeChange();
        meta = c.isEmpty() || type.isAir() ? null : VItemMeta.fromComponents(type, c);
        push();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getData(io.papermc.paper.datacomponent.DataComponentType.Valued<T> type) {
        String id = VComponents.id(type);
        Object v = components().get(id);
        return v == null ? null : (T) VComponents.read(id, v);
    }

    @Override
    public <T> T getDataOrDefault(io.papermc.paper.datacomponent.DataComponentType.Valued<? extends T> type, T fallback) {
        T v = getData(type);
        return v == null ? fallback : v;
    }

    @Override
    public boolean hasData(io.papermc.paper.datacomponent.DataComponentType type) {
        return components().containsKey(VComponents.id(type));
    }

    @Override
    public java.util.Set<io.papermc.paper.datacomponent.DataComponentType> getDataTypes() {
        java.util.Set<io.papermc.paper.datacomponent.DataComponentType> out = new java.util.LinkedHashSet<>();
        for (String id : components().keySet()) {
            var t = id.startsWith("!") ? null : VComponents.type(id);
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    @Override
    public <T> void setData(io.papermc.paper.datacomponent.DataComponentType.Valued<T> type, T value) {
        String id = VComponents.id(type);
        Map<String, Object> c = components();
        c.remove("!" + id);
        c.put(id, VComponents.write(id, value));
        components(c);
    }

    @Override
    public void setData(io.papermc.paper.datacomponent.DataComponentType.NonValued type) {
        String id = VComponents.id(type);
        Map<String, Object> c = components();
        c.remove("!" + id);
        c.put(id, new LinkedHashMap<>());
        components(c);
    }

    @Override
    public void unsetData(io.papermc.paper.datacomponent.DataComponentType type) {
        String id = VComponents.id(type);
        Map<String, Object> c = components();
        c.remove(id);
        c.put("!" + id, new LinkedHashMap<>());
        components(c);
    }

    @Override
    public void resetData(io.papermc.paper.datacomponent.DataComponentType type) {
        String id = VComponents.id(type);
        Map<String, Object> c = components();
        c.remove(id);
        c.remove("!" + id);
        components(c);
    }

    @Override
    public boolean isDataOverridden(io.papermc.paper.datacomponent.DataComponentType type) {
        String id = VComponents.id(type);
        Map<String, Object> c = components();
        return c.containsKey(id) || c.containsKey("!" + id);
    }

    @Override
    public void copyDataFrom(ItemStack source,
            java.util.function.Predicate<io.papermc.paper.datacomponent.DataComponentType> filter) {
        Map<String, Object> c = components();
        of(source).components().forEach((id, v) -> {
            var t = VComponents.type(id.startsWith("!") ? id.substring(1) : id);
            if (t != null && filter.test(t)) {
                c.put(id, v);
            }
        });
        components(c);
    }

    @Override
    public boolean matchesWithoutData(ItemStack item,
            java.util.Set<io.papermc.paper.datacomponent.DataComponentType> exclude, boolean ignoreCount) {
        VItemStack o = of(item);
        if (o.getType() != getType() || (!ignoreCount && o.getAmount() != getAmount())) {
            return false;
        }
        Map<String, Object> a = components();
        Map<String, Object> b = o.components();
        for (var t : exclude) {
            String id = VComponents.id(t);
            a.remove(id);
            a.remove("!" + id);
            b.remove(id);
            b.remove("!" + id);
        }
        return Snbt.write(a).equals(Snbt.write(b));
    }

    // ----- Comparison and copies

    @Override
    public boolean isSimilar(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (stack == this) {
            return true;
        }
        VItemStack o = of(stack);
        pull();
        o.pull();
        if (o.type != type) {
            return false;
        }
        boolean a = hasItemMeta();
        boolean b = o.hasItemMeta();
        return a == b && (!a || meta.equals(o.meta));
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ItemStack s && getAmount() == s.getAmount() && isSimilar(s);
    }

    @Override
    public int hashCode() {
        pull();
        int h = 31 + type.hashCode();
        h = h * 31 + amount;
        return h * 31 + (hasItemMeta() ? meta.hashCode() : 0);
    }

    @Override
    public VItemStack clone() {
        pull();
        VItemStack v = create(type, amount);
        v.meta = meta == null ? null : meta.clone();
        if (hasHandle()) {
            NmsMode.attachCopy(v, this);
        }
        return v;
    }

    @Override
    public String toString() {
        pull();
        return "ItemStack{" + type.name() + " x " + amount + (hasItemMeta() ? ", " + meta.getAsString() : "") + "}";
    }

    @Override
    public Map<String, Object> serialize() {
        pull();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("DataVersion", org.bukkit.Bukkit.getUnsafe().getDataVersion());
        m.put("id", type.getKey().toString());
        m.put("count", amount);
        if (hasItemMeta()) {
            m.put("components", meta.getAsString());
        }
        m.put("schema_version", 1);
        return m;
    }

    @Override
    public byte[] serializeAsBytes() {
        return toSnbt().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public Component effectiveName() {
        pull();
        if (meta != null && meta.displayName() != null) {
            return meta.displayName();
        }
        if (meta != null && meta.itemName != null) {
            return meta.itemName;
        }
        return Component.translatable(translationKey());
    }

    @Override
    public String translationKey() {
        pull();
        return (type.isBlock() ? "block." : "item.") + type.getKey().getNamespace() + "." + type.getKey().getKey();
    }

    @Override
    public boolean isRepairableBy(ItemStack repairMaterial) {
        return false;
    }

    @Override
    public int getMaxItemUseDuration(org.bukkit.entity.LivingEntity entity) {
        return 0;
    }
}
