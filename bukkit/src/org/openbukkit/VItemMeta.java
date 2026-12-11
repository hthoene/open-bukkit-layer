// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * An item's components as Bukkit {@link ItemMeta}: the ones Bukkit names (name, lore, enchantments,
 * flags, damage, persistent data, ...) as fields, every other component kept as it came (parsed
 * SNBT) so it survives a round trip. Kinds of meta for special items (skulls, potions, ...) are
 * generated subclasses that also implement their interface ({@link #create}).
 */
public abstract class VItemMeta extends org.bukkit.craftbukkit.inventory.CraftMetaItem
        implements Damageable, Repairable, VItemMetaMore {
    private static final String CUSTOM_NAME = "minecraft:custom_name";
    private static final String ITEM_NAME = "minecraft:item_name";
    private static final String LORE = "minecraft:lore";
    private static final String ENCHANTMENTS = "minecraft:enchantments";
    private static final String UNBREAKABLE = "minecraft:unbreakable";
    private static final String MODEL_DATA = "minecraft:custom_model_data";
    private static final String CUSTOM_DATA = "minecraft:custom_data";
    private static final String DAMAGE = "minecraft:damage";
    private static final String MAX_DAMAGE = "minecraft:max_damage";
    private static final String REPAIR_COST = "minecraft:repair_cost";
    private static final String TOOLTIP = "minecraft:tooltip_display";
    private static final String GLINT = "minecraft:enchantment_glint_override";
    private static final String MAX_STACK = "minecraft:max_stack_size";
    private static final String BUKKIT_VALUES = "PublicBukkitValues";

    Material type = Material.STONE;
    Component itemName;
    final Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
    final Set<ItemFlag> flags = EnumSet.noneOf(ItemFlag.class);
    boolean unbreakable;
    Integer modelData;
    Integer damage;
    Integer maxDamage;
    Integer repairCost;
    Boolean glint;
    Integer maxStack;
    boolean hideTooltip;
    VPersistentData data = new VPersistentData();
    /** The other components of custom data (besides the persistent data). */
    Map<String, Object> customData = new LinkedHashMap<>();

    protected VItemMeta() {}

    /** The components this meta keeps as they are (for the mixin interfaces of the meta kinds). */
    final Map<String, Object> tags() {
        return unhandledTags;
    }

    /** An empty meta of the right kind for an item type. */
    public static VItemMeta create(Material type) {
        Class<?>[] extra = kind(type);
        try {
            VItemMeta m = type == Material.PLAYER_HEAD
                    ? (NmsMode.attached() ? Impl.of(VSkullMetaHandle.class) : Impl.of(VSkullMeta.class))
                            .getDeclaredConstructor()
                            .newInstance()
                    : extra.length == 1 && extra[0] == org.bukkit.inventory.meta.PotionMeta.class
                            ? Impl.of(VPotionMeta.class)
                                    .getDeclaredConstructor()
                                    .newInstance()
                            : extra.length == 1 && extra[0] == org.bukkit.inventory.meta.FireworkMeta.class
                                    ? Impl.of(VFireworkMeta.class)
                                            .getDeclaredConstructor()
                                            .newInstance()
                                    : extra.length > 0 && VMetaKinds.base(extra[0]) != null
                                            ? Impl.of(
                                                            VMetaKinds.base(extra[0]),
                                                            java.util.Arrays.copyOfRange(extra, 1, extra.length))
                                                    .getDeclaredConstructor()
                                                    .newInstance()
                                            : Impl.of(VItemMeta.class, extra)
                                                    .getDeclaredConstructor()
                                                    .newInstance();
            m.type = type;
            return m;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The meta interface of {@link #create}'s meta for {@code type}: the most specific of its kinds. */
    @SuppressWarnings("unchecked")
    static Class<? extends ItemMeta> metaInterface(Material type) {
        Class<?>[] kinds = kind(type);
        for (Class<?> k : kinds) {
            if (java.util.Arrays.stream(kinds).allMatch(o -> o.isAssignableFrom(k))) {
                return (Class<? extends ItemMeta>) k;
            }
        }
        return kinds.length > 0 ? (Class<? extends ItemMeta>) kinds[0] : ItemMeta.class;
    }

    private static Class<?>[] kind(Material type) {
        String n = type.name();
        Class<?> k;
        if (n.endsWith("_SPAWN_EGG")) {
            k = org.bukkit.inventory.meta.SpawnEggMeta.class;
        } else if (n.startsWith("LEATHER_") || n.equals("WOLF_ARMOR")) {
            k = org.bukkit.inventory.meta.LeatherArmorMeta.class;
        } else if (n.endsWith("_BANNER") && !n.contains("WALL")) {
            k = org.bukkit.inventory.meta.BannerMeta.class;
        } else if (n.equals("SHIELD")) {
            // The base is the shield meta (a banner meta); the generated class adds the block state's.
            return new Class<?>[] {
                org.bukkit.inventory.meta.ShieldMeta.class, org.bukkit.inventory.meta.BlockStateMeta.class
            };
        } else if (n.endsWith("SHULKER_BOX")) {
            k = org.bukkit.inventory.meta.BlockStateMeta.class;
        } else {
            k = switch (n) {
                case "PLAYER_HEAD" -> org.bukkit.inventory.meta.SkullMeta.class;
                case "POTION", "SPLASH_POTION", "LINGERING_POTION", "TIPPED_ARROW" ->
                    org.bukkit.inventory.meta.PotionMeta.class;
                case "ENCHANTED_BOOK" -> org.bukkit.inventory.meta.EnchantmentStorageMeta.class;
                case "GOAT_HORN" -> org.bukkit.inventory.meta.MusicInstrumentMeta.class;
                case "WRITTEN_BOOK", "WRITABLE_BOOK" -> org.bukkit.inventory.meta.BookMeta.class;
                case "FIREWORK_ROCKET" -> org.bukkit.inventory.meta.FireworkMeta.class;
                case "FIREWORK_STAR" -> org.bukkit.inventory.meta.FireworkEffectMeta.class;
                case "FILLED_MAP" -> org.bukkit.inventory.meta.MapMeta.class;
                case "COMPASS" -> org.bukkit.inventory.meta.CompassMeta.class;
                case "CROSSBOW" -> org.bukkit.inventory.meta.CrossbowMeta.class;
                case "BUNDLE" -> org.bukkit.inventory.meta.BundleMeta.class;
                case "SUSPICIOUS_STEW" -> org.bukkit.inventory.meta.SuspiciousStewMeta.class;
                case "ARMOR_STAND" -> com.destroystokyo.paper.inventory.meta.ArmorStandMeta.class;
                case "KNOWLEDGE_BOOK" -> org.bukkit.inventory.meta.KnowledgeBookMeta.class;
                case "OMINOUS_BOTTLE" -> org.bukkit.inventory.meta.OminousBottleMeta.class;
                case "AXOLOTL_BUCKET" -> org.bukkit.inventory.meta.AxolotlBucketMeta.class;
                case "TROPICAL_FISH_BUCKET" -> org.bukkit.inventory.meta.TropicalFishBucketMeta.class;
                default -> null;
            };
        }
        if ((k == null || k == org.bukkit.inventory.meta.LeatherArmorMeta.class)
                && VMetaKinds.VArmorMeta.trimmable(type)) {
            // Armor that takes trims (the trimmable_armor item tag); dyeable armor is also colourable.
            return k == null
                    ? new Class<?>[] {org.bukkit.inventory.meta.ArmorMeta.class}
                    : new Class<?>[] {
                        org.bukkit.inventory.meta.ArmorMeta.class, k, org.bukkit.inventory.meta.ColorableArmorMeta.class
                    };
        }
        return k == null || k == ItemMeta.class ? new Class<?>[0] : new Class<?>[] {k};
    }

    // ----- Components

    /** Reads the components of an item (parsed SNBT compound). */
    @SuppressWarnings("unchecked")
    static VItemMeta fromComponents(Material type, Map<String, Object> components) {
        VItemMeta m = create(type);
        for (var e : components.entrySet()) {
            String k = e.getKey().startsWith("minecraft:") || e.getKey().startsWith("!")
                    ? e.getKey()
                    : "minecraft:" + e.getKey();
            Object v = e.getValue();
            switch (k) {
                case CUSTOM_NAME -> m.displayName = text(v);
                case ITEM_NAME -> m.itemName = text(v);
                case LORE -> {
                    m.lore = new ArrayList<>();
                    if (v instanceof List<?> l) {
                        l.forEach(x -> m.lore.add(text(x)));
                    }
                }
                case ENCHANTMENTS -> {
                    Object levels = v instanceof Map<?, ?> map && map.get("levels") instanceof Map<?, ?> l ? l : v;
                    if (levels instanceof Map<?, ?> map) {
                        map.forEach((id, lvl) -> {
                            NamespacedKey key = NamespacedKey.fromString(id.toString());
                            Enchantment ench = key == null ? null : Registry.ENCHANTMENT.get(key);
                            if (ench != null && lvl instanceof Number n) {
                                m.enchants.put(ench, n.intValue());
                            }
                        });
                    }
                }
                case UNBREAKABLE -> m.unbreakable = true;
                case MODEL_DATA -> {
                    if (v instanceof Map<?, ?> map
                            && map.get("floats") instanceof List<?> f
                            && !f.isEmpty()
                            && f.getFirst() instanceof Number n) {
                        m.modelData = n.intValue();
                    } else {
                        m.unhandledTags.put(k, v);
                    }
                }
                case CUSTOM_DATA -> {
                    if (v instanceof Map<?, ?> map) {
                        Map<String, Object> cd = new LinkedHashMap<>((Map<String, Object>) map);
                        if (cd.remove(BUKKIT_VALUES) instanceof Map<?, ?> pdc) {
                            m.data = VPersistentData.fromNbt((Map<String, Object>) pdc);
                        }
                        m.customData = cd;
                    }
                }
                case DAMAGE -> m.damage = v instanceof Number n ? n.intValue() : null;
                case MAX_DAMAGE -> m.maxDamage = v instanceof Number n ? n.intValue() : null;
                case REPAIR_COST -> m.repairCost = v instanceof Number n ? n.intValue() : null;
                case GLINT -> m.glint = v instanceof Boolean b ? b : v instanceof Number n ? n.intValue() != 0 : null;
                case MAX_STACK -> m.maxStack = v instanceof Number n ? n.intValue() : null;
                case TOOLTIP -> {
                    if (v instanceof Map<?, ?> map) {
                        Object hide = map.get("hide_tooltip");
                        m.hideTooltip = Boolean.TRUE.equals(hide) || (hide instanceof Number n && n.intValue() != 0);
                        if (map.get("hidden_components") instanceof List<?> hidden) {
                            for (Object h : hidden) {
                                ItemFlag f = flagOf(h.toString());
                                if (f != null) {
                                    m.flags.add(f);
                                }
                            }
                        }
                    }
                }
                default -> m.unhandledTags.put(k, v);
            }
        }
        return m;
    }

    private static ItemFlag flagOf(String component) {
        return switch (component.replace("minecraft:", "")) {
            case "enchantments" -> ItemFlag.HIDE_ENCHANTS;
            case "attribute_modifiers" -> ItemFlag.HIDE_ATTRIBUTES;
            case "unbreakable" -> ItemFlag.HIDE_UNBREAKABLE;
            case "can_break" -> ItemFlag.HIDE_DESTROYS;
            case "can_place_on" -> ItemFlag.HIDE_PLACED_ON;
            case "dyed_color" -> ItemFlag.HIDE_DYE;
            case "trim" -> ItemFlag.HIDE_ARMOR_TRIM;
            case "stored_enchantments" -> ItemFlag.HIDE_STORED_ENCHANTS;
            default -> null;
        };
    }

    private static List<String> hiddenOf(ItemFlag f) {
        return switch (f.name()) {
            case "HIDE_ENCHANTS" -> List.of("minecraft:enchantments");
            case "HIDE_ATTRIBUTES" -> List.of("minecraft:attribute_modifiers");
            case "HIDE_UNBREAKABLE" -> List.of("minecraft:unbreakable");
            case "HIDE_DESTROYS" -> List.of("minecraft:can_break");
            case "HIDE_PLACED_ON" -> List.of("minecraft:can_place_on");
            case "HIDE_DYE" -> List.of("minecraft:dyed_color");
            case "HIDE_ARMOR_TRIM" -> List.of("minecraft:trim");
            case "HIDE_STORED_ENCHANTS" -> List.of("minecraft:stored_enchantments");
            case "HIDE_ADDITIONAL_TOOLTIP" ->
                List.of(
                        "minecraft:potion_contents",
                        "minecraft:written_book_content",
                        "minecraft:firework_explosion",
                        "minecraft:fireworks",
                        "minecraft:banner_patterns",
                        "minecraft:jukebox_playable");
            default -> List.of();
        };
    }

    static Component text(Object snbt) {
        if (snbt instanceof String s) {
            return Component.text(s);
        }
        try {
            return GsonComponentSerializer.gson().deserializeFromTree(Snbt.json(snbt));
        } catch (RuntimeException e) {
            return Component.text(String.valueOf(snbt));
        }
    }

    static Object snbtText(Component c) {
        return Snbt.parse(GsonComponentSerializer.gson().serialize(c));
    }

    /** The components this meta sets, as a parsed SNBT compound. */
    Map<String, Object> toComponents() {
        Map<String, Object> out = new LinkedHashMap<>(unhandledTags);
        if (displayName != null) {
            out.put(CUSTOM_NAME, snbtText(displayName));
        }
        if (itemName != null) {
            out.put(ITEM_NAME, snbtText(itemName));
        }
        if (lore != null && !lore.isEmpty()) {
            List<Object> l = new ArrayList<>();
            lore.forEach(c -> l.add(snbtText(c)));
            out.put(LORE, l);
        }
        if (!enchants.isEmpty()) {
            Map<String, Object> e = new LinkedHashMap<>();
            enchants.forEach((k, v) -> e.put(k.getKey().toString(), v));
            out.put(ENCHANTMENTS, e);
        }
        if (unbreakable) {
            out.put(UNBREAKABLE, new LinkedHashMap<>());
        }
        if (modelData != null) {
            out.put(MODEL_DATA, new LinkedHashMap<>(Map.of("floats", List.of((float) (int) modelData))));
        }
        if (!data.isEmpty() || !customData.isEmpty()) {
            Map<String, Object> cd = new LinkedHashMap<>(customData);
            if (!data.isEmpty()) {
                cd.put(BUKKIT_VALUES, data.toNbt());
            }
            out.put(CUSTOM_DATA, cd);
        }
        if (damage != null && damage > 0) {
            out.put(DAMAGE, damage);
        }
        if (maxDamage != null) {
            out.put(MAX_DAMAGE, maxDamage);
        }
        if (repairCost != null) {
            out.put(REPAIR_COST, repairCost);
        }
        if (glint != null) {
            out.put(GLINT, glint);
        }
        if (maxStack != null) {
            out.put(MAX_STACK, maxStack);
        }
        if (hideTooltip || !flags.isEmpty()) {
            Map<String, Object> t = new LinkedHashMap<>();
            if (hideTooltip) {
                t.put("hide_tooltip", true);
            }
            List<Object> hidden = new ArrayList<>();
            flags.forEach(f -> hidden.addAll(hiddenOf(f)));
            if (!hidden.isEmpty()) {
                t.put("hidden_components", hidden);
            }
            out.put(TOOLTIP, t);
        }
        return inRegistryOrder(out);
    }

    /** The positions of the data component types in their registry (Vanilla's order). */
    private static volatile Map<String, Integer> componentOrder;

    /**
     * The components in the order of their types' registry, as the server writes a stack (a
     * component a plugin set first does not come first): its NBT and hover text then match.
     */
    private static Map<String, Object> inRegistryOrder(Map<String, Object> components) {
        if (components.size() < 2) {
            return components;
        }
        Map<String, Integer> order = componentOrder;
        if (order == null) {
            try {
                Map<String, Integer> o = new java.util.HashMap<>();
                for (io.papermc.paper.datacomponent.DataComponentType type : org.bukkit.Registry.DATA_COMPONENT_TYPE) {
                    o.put(type.getKey().toString(), o.size());
                }
                if (o.isEmpty()) {
                    return components;
                }
                order = o;
                componentOrder = o;
            } catch (RuntimeException e) {
                return components;
            }
        }
        Map<String, Integer> positions = order;
        List<Map.Entry<String, Object>> entries = new ArrayList<>(components.entrySet());
        entries.sort(java.util.Comparator.comparingInt(e -> positions.getOrDefault(
                e.getKey().startsWith("!") ? e.getKey().substring(1) : e.getKey(), Integer.MAX_VALUE)));
        Map<String, Object> out = new LinkedHashMap<>();
        entries.forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    // ----- Names and lore

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    @Override
    public boolean hasDisplayName() {
        return displayName != null;
    }

    @Override
    public Component displayName() {
        return displayName;
    }

    @Override
    public void displayName(Component name) {
        displayName = name;
    }

    @Override
    public boolean hasCustomName() {
        return displayName != null;
    }

    @Override
    public Component customName() {
        return displayName;
    }

    @Override
    public void customName(Component name) {
        displayName = name;
    }

    @Override
    public String getDisplayName() {
        return displayName == null ? "" : LEGACY.serialize(displayName);
    }

    @Override
    public void setDisplayName(String name) {
        displayName = name == null ? null : LEGACY.deserialize(name);
    }

    @Override
    public boolean hasItemName() {
        return itemName != null;
    }

    @Override
    public Component itemName() {
        return itemName == null ? Component.empty() : itemName;
    }

    @Override
    public void itemName(Component name) {
        itemName = name;
    }

    @Override
    public String getItemName() {
        return itemName == null ? "" : LEGACY.serialize(itemName);
    }

    @Override
    public void setItemName(String name) {
        itemName = name == null ? null : LEGACY.deserialize(name);
    }

    @Override
    public boolean hasLore() {
        return lore != null && !lore.isEmpty();
    }

    @Override
    public List<Component> lore() {
        return lore == null ? null : new ArrayList<>(lore);
    }

    @Override
    public void lore(List<? extends Component> lines) {
        lore = lines == null ? null : new ArrayList<>(lines);
    }

    @Override
    public List<String> getLore() {
        if (lore == null) {
            return null;
        }
        List<String> out = new ArrayList<>();
        lore.forEach(c -> out.add(LEGACY.serialize(c)));
        return out;
    }

    @Override
    public void setLore(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            // as Paper: no lines, no lore
            lore = null;
            return;
        }
        lore = new ArrayList<>();
        lines.forEach(l -> lore.add(LEGACY.deserialize(l)));
    }

    // ----- Enchantments and flags

    @Override
    public boolean hasEnchants() {
        return !enchants.isEmpty();
    }

    @Override
    public boolean hasEnchant(Enchantment ench) {
        return enchants.containsKey(ench);
    }

    @Override
    public int getEnchantLevel(Enchantment ench) {
        return enchants.getOrDefault(ench, 0);
    }

    @Override
    public Map<Enchantment, Integer> getEnchants() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(enchants));
    }

    @Override
    public boolean addEnchant(Enchantment ench, int level, boolean ignoreLevelRestriction) {
        if (!ignoreLevelRestriction && (level < ench.getStartLevel() || level > ench.getMaxLevel())) {
            return false;
        }
        Integer old = enchants.put(ench, level);
        return old == null || old != level;
    }

    @Override
    public boolean removeEnchant(Enchantment ench) {
        return enchants.remove(ench) != null;
    }

    @Override
    public void removeEnchantments() {
        enchants.clear();
    }

    @Override
    public boolean hasConflictingEnchant(Enchantment ench) {
        for (Enchantment e : enchants.keySet()) {
            if (!e.equals(ench) && e.conflictsWith(ench)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void addItemFlags(ItemFlag... itemFlags) {
        flags.addAll(List.of(itemFlags));
    }

    @Override
    public void removeItemFlags(ItemFlag... itemFlags) {
        List.of(itemFlags).forEach(flags::remove);
    }

    @Override
    public Set<ItemFlag> getItemFlags() {
        return Set.copyOf(flags);
    }

    @Override
    public boolean hasItemFlag(ItemFlag flag) {
        return flags.contains(flag);
    }

    @Override
    public boolean isHideTooltip() {
        return hideTooltip;
    }

    @Override
    public void setHideTooltip(boolean hide) {
        hideTooltip = hide;
    }

    @Override
    public boolean hasEnchantmentGlintOverride() {
        return glint != null;
    }

    @Override
    public Boolean getEnchantmentGlintOverride() {
        if (glint == null) {
            throw new IllegalStateException("no glint override");
        }
        return glint;
    }

    @Override
    public void setEnchantmentGlintOverride(Boolean override) {
        glint = override;
    }

    // ----- Other properties

    @Override
    public boolean isUnbreakable() {
        return unbreakable;
    }

    @Override
    public void setUnbreakable(boolean unbreakable) {
        this.unbreakable = unbreakable;
    }

    @Override
    public boolean hasCustomModelData() {
        return modelData != null;
    }

    @Override
    public int getCustomModelData() {
        if (modelData == null) {
            throw new IllegalStateException("no custom model data");
        }
        return modelData;
    }

    @Override
    public void setCustomModelData(Integer data) {
        modelData = data;
    }

    @Override
    public boolean hasCustomModelDataComponent() {
        return modelData != null || unhandledTags.containsKey(MODEL_DATA);
    }

    /** The {@code minecraft:custom_model_data} component (floats, flags, strings, colors). */
    @Override
    public org.bukkit.inventory.meta.components.CustomModelDataComponent getCustomModelDataComponent() {
        VCustomModelData c = new VCustomModelData();
        if (modelData != null) {
            c.setFloats(List.of((float) (int) modelData));
        } else if (unhandledTags.get(MODEL_DATA) instanceof Map<?, ?> m) {
            c.read(m);
        }
        return c;
    }

    @Override
    public void setCustomModelDataComponent(org.bukkit.inventory.meta.components.CustomModelDataComponent component) {
        modelData = null;
        unhandledTags.remove(MODEL_DATA);
        if (component == null) {
            return;
        }
        List<Float> floats = component.getFloats();
        if (floats.size() == 1
                && component.getFlags().isEmpty()
                && component.getStrings().isEmpty()
                && component.getColors().isEmpty()
                && floats.getFirst() == (float) (int) (float) floats.getFirst()) {
            modelData = (int) (float) floats.getFirst();
            return;
        }
        Map<String, Object> m = VCustomModelData.write(component);
        if (!m.isEmpty()) {
            unhandledTags.put(MODEL_DATA, m);
        }
    }

    // ----- Simple components kept as they are in the item's data

    private NamespacedKey keyComponent(String component) {
        return unhandledTags.get(component) instanceof String id ? NamespacedKey.fromString(id) : null;
    }

    private void setKeyComponent(String component, NamespacedKey key) {
        if (key == null) {
            unhandledTags.remove(component);
        } else {
            unhandledTags.put(component, key.toString());
        }
    }

    private static final String ITEM_MODEL = "minecraft:item_model";
    private static final String TOOLTIP_STYLE = "minecraft:tooltip_style";
    private static final String ENCHANTABLE = "minecraft:enchantable";
    private static final String GLIDER = "minecraft:glider";
    private static final String RARITY = "minecraft:rarity";
    private static final String DAMAGE_RESISTANT = "minecraft:damage_resistant";
    private static final String USE_REMAINDER = "minecraft:use_remainder";

    @Override
    public boolean hasItemModel() {
        return keyComponent(ITEM_MODEL) != null;
    }

    @Override
    public NamespacedKey getItemModel() {
        return keyComponent(ITEM_MODEL);
    }

    @Override
    public void setItemModel(NamespacedKey key) {
        setKeyComponent(ITEM_MODEL, key);
    }

    @Override
    public boolean hasTooltipStyle() {
        return keyComponent(TOOLTIP_STYLE) != null;
    }

    @Override
    public NamespacedKey getTooltipStyle() {
        return keyComponent(TOOLTIP_STYLE);
    }

    @Override
    public void setTooltipStyle(NamespacedKey key) {
        setKeyComponent(TOOLTIP_STYLE, key);
    }

    @Override
    public boolean hasEnchantable() {
        return unhandledTags.get(ENCHANTABLE) instanceof Map<?, ?> m && m.get("value") instanceof Number;
    }

    @Override
    public int getEnchantable() {
        if (unhandledTags.get(ENCHANTABLE) instanceof Map<?, ?> m && m.get("value") instanceof Number n) {
            return n.intValue();
        }
        throw new IllegalStateException("no enchantable");
    }

    @Override
    public void setEnchantable(Integer value) {
        if (value != null && value < 1) {
            throw new IllegalArgumentException("Enchantable must be positive");
        }
        if (value == null) {
            unhandledTags.remove(ENCHANTABLE);
        } else {
            unhandledTags.put(ENCHANTABLE, new LinkedHashMap<>(Map.of("value", value)));
        }
    }

    @Override
    public boolean isGlider() {
        return unhandledTags.containsKey(GLIDER);
    }

    @Override
    public void setGlider(boolean glider) {
        if (glider) {
            unhandledTags.put(GLIDER, new LinkedHashMap<>());
        } else {
            unhandledTags.remove(GLIDER);
        }
    }

    /** Fire resistant: damage resistant to {@code #minecraft:is_fire}. */
    @Override
    public boolean isFireResistant() {
        return unhandledTags.get(DAMAGE_RESISTANT) instanceof Map<?, ?> m
                && "#minecraft:is_fire".equals(m.get("types"));
    }

    @Override
    public void setFireResistant(boolean fireResistant) {
        if (fireResistant) {
            unhandledTags.put(DAMAGE_RESISTANT, new LinkedHashMap<>(Map.of("types", "#minecraft:is_fire")));
        } else if (isFireResistant()) {
            unhandledTags.remove(DAMAGE_RESISTANT);
        }
    }

    @Override
    public boolean hasDamageResistant() {
        return unhandledTags.get(DAMAGE_RESISTANT) instanceof Map<?, ?> m && m.get("types") instanceof String;
    }

    @Override
    public org.bukkit.Tag<org.bukkit.damage.DamageType> getDamageResistant() {
        if (unhandledTags.get(DAMAGE_RESISTANT) instanceof Map<?, ?> m
                && m.get("types") instanceof String t
                && t.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(t.substring(1));
            return key == null
                    ? null
                    : org.bukkit.Bukkit.getTag(
                            org.bukkit.tag.DamageTypeTags.REGISTRY_DAMAGE_TYPES,
                            key,
                            org.bukkit.damage.DamageType.class);
        }
        return null;
    }

    @Override
    public void setDamageResistant(org.bukkit.Tag<org.bukkit.damage.DamageType> tag) {
        if (tag == null) {
            unhandledTags.remove(DAMAGE_RESISTANT);
        } else {
            if (tag instanceof org.openbukkit.registry.VTag<?> t && !"minecraft:damage_type".equals(t.registry())) {
                // as Paper: the tag of another registry is no damage type tag
                throw new ClassCastException("Tag " + tag.getKey() + " is no damage type tag");
            }
            unhandledTags.put(DAMAGE_RESISTANT, new LinkedHashMap<>(Map.of("types", "#" + tag.getKey())));
        }
    }

    @Override
    public boolean hasRarity() {
        return unhandledTags.get(RARITY) instanceof String;
    }

    @Override
    public org.bukkit.inventory.ItemRarity getRarity() {
        if (unhandledTags.get(RARITY) instanceof String r) {
            try {
                return org.bukkit.inventory.ItemRarity.valueOf(r.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                // unknown rarity
            }
        }
        throw new IllegalStateException("no rarity");
    }

    @Override
    public void setRarity(org.bukkit.inventory.ItemRarity rarity) {
        if (rarity == null) {
            unhandledTags.remove(RARITY);
        } else {
            unhandledTags.put(RARITY, rarity.name().toLowerCase(Locale.ROOT));
        }
    }

    private static final String TOOL = "minecraft:tool";
    private static final String FOOD = "minecraft:food";
    private static final String USE_COOLDOWN = "minecraft:use_cooldown";
    private static final String EQUIPPABLE = "minecraft:equippable";
    private static final String JUKEBOX_PLAYABLE = "minecraft:jukebox_playable";

    @Override
    public boolean hasTool() {
        return unhandledTags.containsKey(TOOL);
    }

    @Override
    public org.bukkit.inventory.meta.components.ToolComponent getTool() {
        return new VMetaComponents.Tool(unhandledTags.get(TOOL));
    }

    @Override
    public void setTool(org.bukkit.inventory.meta.components.ToolComponent tool) {
        if (tool == null) {
            unhandledTags.remove(TOOL);
            return;
        }
        VMetaComponents.Tool own = tool instanceof VMetaComponents.Tool t ? t : new VMetaComponents.Tool(null);
        if (own != tool) {
            own.setDefaultMiningSpeed(tool.getDefaultMiningSpeed());
            own.setDamagePerBlock(tool.getDamagePerBlock());
            own.setRules(tool.getRules());
        }
        unhandledTags.put(TOOL, Snbt.parse(Snbt.write(own.data)));
    }

    @Override
    public boolean hasFood() {
        return unhandledTags.containsKey(FOOD);
    }

    @Override
    public org.bukkit.inventory.meta.components.FoodComponent getFood() {
        return new VMetaComponents.Food(unhandledTags.get(FOOD));
    }

    @Override
    public void setFood(org.bukkit.inventory.meta.components.FoodComponent food) {
        if (food == null) {
            unhandledTags.remove(FOOD);
            return;
        }
        VMetaComponents.Food own = new VMetaComponents.Food(null);
        own.setNutrition(food.getNutrition());
        own.setSaturation(food.getSaturation());
        own.setCanAlwaysEat(food.canAlwaysEat());
        unhandledTags.put(FOOD, own.data);
    }

    @Override
    public boolean hasUseCooldown() {
        return unhandledTags.containsKey(USE_COOLDOWN);
    }

    @Override
    public org.bukkit.inventory.meta.components.UseCooldownComponent getUseCooldown() {
        return new VMetaComponents.UseCooldown(unhandledTags.get(USE_COOLDOWN));
    }

    @Override
    public void setUseCooldown(org.bukkit.inventory.meta.components.UseCooldownComponent cooldown) {
        if (cooldown == null) {
            unhandledTags.remove(USE_COOLDOWN);
            return;
        }
        VMetaComponents.UseCooldown own = new VMetaComponents.UseCooldown(null);
        own.setCooldownSeconds(cooldown.getCooldownSeconds());
        own.setCooldownGroup(cooldown.getCooldownGroup());
        unhandledTags.put(USE_COOLDOWN, own.data);
    }

    @Override
    public boolean hasEquippable() {
        return unhandledTags.containsKey(EQUIPPABLE);
    }

    @Override
    public org.bukkit.inventory.meta.components.EquippableComponent getEquippable() {
        return new VMetaComponents.Equippable(unhandledTags.get(EQUIPPABLE));
    }

    @Override
    public void setEquippable(org.bukkit.inventory.meta.components.EquippableComponent equippable) {
        if (equippable == null) {
            unhandledTags.remove(EQUIPPABLE);
            return;
        }
        VMetaComponents.Equippable own =
                equippable instanceof VMetaComponents.Equippable e ? e : new VMetaComponents.Equippable(null);
        if (own != equippable) {
            own.setSlot(equippable.getSlot());
            own.setEquipSound(equippable.getEquipSound());
            own.setModel(equippable.getModel());
            own.setCameraOverlay(equippable.getCameraOverlay());
            own.setAllowedEntities(equippable.getAllowedEntities());
            own.setDispensable(equippable.isDispensable());
            own.setSwappable(equippable.isSwappable());
            own.setDamageOnHurt(equippable.isDamageOnHurt());
            own.setEquipOnInteract(equippable.isEquipOnInteract());
            own.setCanBeSheared(equippable.canBeSheared());
            own.setShearingSound(equippable.getShearingSound());
        }
        unhandledTags.put(EQUIPPABLE, Snbt.parse(Snbt.write(own.data)));
    }

    @Override
    public boolean hasJukeboxPlayable() {
        return unhandledTags.containsKey(JUKEBOX_PLAYABLE);
    }

    @Override
    public org.bukkit.inventory.meta.components.JukeboxPlayableComponent getJukeboxPlayable() {
        return new VMetaComponents.JukeboxPlayable(unhandledTags.get(JUKEBOX_PLAYABLE));
    }

    @Override
    public void setJukeboxPlayable(org.bukkit.inventory.meta.components.JukeboxPlayableComponent jukebox) {
        if (jukebox == null || jukebox.getSongKey() == null) {
            unhandledTags.remove(JUKEBOX_PLAYABLE);
        } else {
            unhandledTags.put(JUKEBOX_PLAYABLE, jukebox.getSongKey().toString());
        }
    }

    @Override
    public boolean hasUseRemainder() {
        return unhandledTags.containsKey(USE_REMAINDER);
    }

    @Override
    public org.bukkit.inventory.ItemStack getUseRemainder() {
        Object v = unhandledTags.get(USE_REMAINDER);
        return v == null ? null : VItemStack.fromSnbt(Snbt.write(v));
    }

    @Override
    public void setUseRemainder(org.bukkit.inventory.ItemStack remainder) {
        if (remainder != null && remainder.isEmpty()) {
            throw new IllegalArgumentException("Use remainder cannot be empty; null removes it");
        }
        if (remainder == null) {
            unhandledTags.remove(USE_REMAINDER);
        } else {
            unhandledTags.put(USE_REMAINDER, Snbt.parse(VItemStack.of(remainder).toSnbt()));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasLocalizedName() {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getLocalizedName() {
        // gone from the game since 1.20.5; Paper answers the display name
        return hasDisplayName() ? getDisplayName() : "";
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setLocalizedName(String name) {
        // gone from the game since 1.20.5; as on Paper, nothing is kept
    }

    @Override
    public void setVersion(int version) {
        // the data version of the components; they are always the current one here
    }

    // ----- Stored enchantments (EnchantmentStorageMeta: the minecraft:stored_enchantments component)

    private static final String STORED = "minecraft:stored_enchantments";

    @SuppressWarnings("unchecked")
    private Map<String, Object> storedLevels(boolean create) {
        Object v = unhandledTags.get(STORED);
        if (v instanceof Map<?, ?> m && m.get("levels") instanceof Map<?, ?> l) {
            v = l;
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) m);
            if (create) {
                unhandledTags.put(STORED, copy);
            }
            return copy;
        }
        Map<String, Object> empty = new LinkedHashMap<>();
        if (create) {
            unhandledTags.put(STORED, empty);
        }
        return empty;
    }

    public boolean hasStoredEnchants() {
        return !storedLevels(false).isEmpty();
    }

    public boolean hasStoredEnchant(Enchantment ench) {
        return storedLevels(false).containsKey(ench.getKey().toString());
    }

    public int getStoredEnchantLevel(Enchantment ench) {
        return storedLevels(false).get(ench.getKey().toString()) instanceof Number n ? n.intValue() : 0;
    }

    public Map<Enchantment, Integer> getStoredEnchants() {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        storedLevels(false).forEach((id, lvl) -> {
            NamespacedKey key = NamespacedKey.fromString(id);
            Enchantment ench = key == null ? null : Registry.ENCHANTMENT.get(key);
            if (ench != null && lvl instanceof Number n) {
                out.put(ench, n.intValue());
            }
        });
        return out;
    }

    public boolean addStoredEnchant(Enchantment ench, int level, boolean ignoreLevelRestriction) {
        if (!ignoreLevelRestriction && (level < ench.getStartLevel() || level > ench.getMaxLevel())) {
            return false;
        }
        Object old = storedLevels(true).put(ench.getKey().toString(), level);
        return !(old instanceof Number n) || n.intValue() != level;
    }

    public boolean removeStoredEnchant(Enchantment ench) {
        Map<String, Object> levels = storedLevels(true);
        boolean removed = levels.remove(ench.getKey().toString()) != null;
        if (levels.isEmpty()) {
            unhandledTags.remove(STORED);
        }
        return removed;
    }

    public boolean hasConflictingStoredEnchant(Enchantment ench) {
        for (Enchantment e : getStoredEnchants().keySet()) {
            if (!e.equals(ench) && e.conflictsWith(ench)) {
                return true;
            }
        }
        return false;
    }

    // ----- The instrument of a goat horn (MusicInstrumentMeta: the minecraft:instrument component)

    private static final String INSTRUMENT = "minecraft:instrument";

    public org.bukkit.MusicInstrument getInstrument() {
        if (unhandledTags.get(INSTRUMENT) instanceof String id) {
            NamespacedKey key = NamespacedKey.fromString(id);
            return key == null ? null : Registry.INSTRUMENT.get(key);
        }
        return null;
    }

    public void setInstrument(org.bukkit.MusicInstrument instrument) {
        if (instrument == null) {
            unhandledTags.remove(INSTRUMENT);
        } else {
            unhandledTags.put(INSTRUMENT, instrument.getKey().toString());
        }
    }

    @Override
    public boolean hasMaxStackSize() {
        return maxStack != null;
    }

    @Override
    public int getMaxStackSize() {
        if (maxStack == null) {
            throw new IllegalStateException("no max stack size");
        }
        return maxStack;
    }

    @Override
    public void setMaxStackSize(Integer max) {
        maxStack = max;
    }

    @Override
    public PersistentDataContainer getPersistentDataContainer() {
        return data;
    }

    /** The deprecated tag container: a view of the persistent data container. */
    @Override
    @SuppressWarnings("deprecation")
    public org.bukkit.inventory.meta.tags.CustomItemTagContainer getCustomTagContainer() {
        return new VItemTags(data);
    }

    @Override
    public boolean hasDamage() {
        return damage != null && damage > 0;
    }

    @Override
    public int getDamage() {
        return damage == null ? 0 : damage;
    }

    @Override
    public void setDamage(int damage) {
        this.damage = damage;
    }

    @Override
    public boolean hasDamageValue() {
        return damage != null;
    }

    @Override
    public void resetDamage() {
        damage = null;
    }

    @Override
    public boolean hasMaxDamage() {
        return maxDamage != null;
    }

    @Override
    public int getMaxDamage() {
        if (maxDamage == null) {
            throw new IllegalStateException("no max damage");
        }
        return maxDamage;
    }

    @Override
    public void setMaxDamage(Integer maxDamage) {
        this.maxDamage = maxDamage;
    }

    @Override
    public boolean hasRepairCost() {
        return repairCost != null;
    }

    @Override
    public int getRepairCost() {
        return repairCost == null ? 0 : repairCost;
    }

    @Override
    public void setRepairCost(int cost) {
        repairCost = cost;
    }

    @Override
    public String getAsString() {
        return Snbt.write(toComponents());
    }

    /** The components in the item argument's syntax ({@code [name=value,...]}), as {@code /give} takes them. */
    @Override
    public String getAsComponentString() {
        StringBuilder b = new StringBuilder("[");
        for (var e : toComponents().entrySet()) {
            b.append(b.length() > 1 ? "," : "").append(e.getKey()).append('=').append(Snbt.writeSpaced(e.getValue()));
        }
        return b.append(']').toString();
    }

    @Override
    public Map<String, Object> serialize() {
        // CraftBukkit's keys for what they cover (as Paper writes them), the other components
        // in this layer's own key (with the item type they belong to)
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("meta-type", "UNSPECIFIC");
        Map<String, Object> rest = toComponents();
        if (displayName != null) {
            out.put("display-name", GsonComponentSerializer.gson().serialize(displayName));
            rest.remove(CUSTOM_NAME);
        }
        if (itemName != null) {
            out.put("item-name", GsonComponentSerializer.gson().serialize(itemName));
            rest.remove(ITEM_NAME);
        }
        if (lore != null && !lore.isEmpty()) {
            List<String> l = new ArrayList<>();
            lore.forEach(c -> l.add(GsonComponentSerializer.gson().serialize(c)));
            out.put("lore", l);
            rest.remove(LORE);
        }
        if (!enchants.isEmpty()) {
            Map<String, Object> e = new LinkedHashMap<>();
            enchants.forEach((k, v) -> e.put(k.getKey().toString(), v));
            out.put("enchants", e);
            rest.remove(ENCHANTMENTS);
        }
        if (repairCost != null) {
            out.put("repair-cost", repairCost);
            rest.remove(REPAIR_COST);
        }
        if (unbreakable) {
            out.put("Unbreakable", true);
            rest.remove(UNBREAKABLE);
        }
        if (damage != null && damage > 0) {
            out.put("Damage", damage);
            rest.remove(DAMAGE);
        }
        if (!rest.isEmpty()) {
            out.put("item-type", type.getKey().toString());
            out.put("components", Snbt.write(rest));
        }
        return out;
    }

    /**
     * A meta from a {@link #serialize()} map (CraftBukkit's {@code SerializableMeta}): this
     * layer's components, then CraftBukkit's keys on top ({@code display-name}, {@code lore} as
     * JSON or legacy text, {@code enchants}, {@code Damage}, ...).
     */
    @SuppressWarnings("unchecked")
    public static ItemMeta deserialize(Map<String, Object> map) {
        Material type = map.get("item-type") instanceof String t ? Material.matchMaterial(t) : null;
        if (type == null || type.isAir()) {
            type = metaTypeMaterial(String.valueOf(map.get("meta-type")));
        }
        VItemMeta m = map.get("components") instanceof String c
                        && !c.isBlank()
                        && Snbt.parse(c) instanceof Map<?, ?> components
                ? fromComponents(type, (Map<String, Object>) components)
                : create(type);
        if (map.containsKey("display-name")) {
            m.displayName = configText(map.get("display-name"));
        }
        if (map.containsKey("item-name")) {
            m.itemName = configText(map.get("item-name"));
        }
        if (map.get("lore") instanceof List<?> l) {
            m.lore = new ArrayList<>();
            l.forEach(x -> m.lore.add(configText(x)));
        }
        if (map.get("enchants") instanceof Map<?, ?> e) {
            e.forEach((k, v) -> {
                Enchantment ench = enchantmentNamed(String.valueOf(k));
                if (ench != null && v instanceof Number n) {
                    m.enchants.put(ench, n.intValue());
                }
            });
        }
        if (map.get("ItemFlags") instanceof java.util.Collection<?> f) {
            for (Object o : f) {
                try {
                    m.flags.add(ItemFlag.valueOf(String.valueOf(o)));
                } catch (IllegalArgumentException ex) {
                    // unknown flag
                }
            }
        }
        if (map.get("Unbreakable") instanceof Boolean b) {
            m.unbreakable = b;
        }
        if (map.get("Damage") instanceof Number n) {
            m.damage = n.intValue();
        }
        if (map.get("repair-cost") instanceof Number n) {
            m.repairCost = n.intValue();
        }
        if (map.get("custom-model-data") instanceof Number n) {
            m.modelData = n.intValue();
        }
        if (map.get("max-stack-size") instanceof Number n) {
            m.maxStack = n.intValue();
        }
        return m;
    }

    /** A text of a configuration map: JSON as CraftBukkit writes it, else legacy text. */
    private static Component configText(Object v) {
        String s = String.valueOf(v);
        String t = s.strip();
        if (t.startsWith("{") || t.startsWith("[") || t.startsWith("\"")) {
            try {
                return GsonComponentSerializer.gson().deserialize(t);
            } catch (RuntimeException e) {
                // not JSON after all
            }
        }
        return LEGACY.deserialize(s);
    }

    /** An enchantment by key or old Bukkit name ({@code DAMAGE_ALL}). */
    @SuppressWarnings("deprecation")
    private static Enchantment enchantmentNamed(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        Enchantment e = key == null ? null : Registry.ENCHANTMENT.get(key);
        if (e != null) {
            return e;
        }
        for (Enchantment x : Registry.ENCHANTMENT) {
            if (x.getName().equalsIgnoreCase(name)) {
                return x;
            }
        }
        return null;
    }

    /** An item of CraftBukkit's meta type names, for maps without an item type. */
    private static Material metaTypeMaterial(String metaType) {
        Material m = switch (metaType) {
            case "SKULL" -> Material.PLAYER_HEAD;
            case "LEATHER_ARMOR", "COLORABLE_ARMOR" -> Material.LEATHER_CHESTPLATE;
            case "MAP" -> Material.FILLED_MAP;
            case "POTION" -> Material.POTION;
            case "ENCHANTED" -> Material.ENCHANTED_BOOK;
            case "BOOK" -> Material.WRITABLE_BOOK;
            case "BOOK_SIGNED" -> Material.WRITTEN_BOOK;
            case "FIREWORK" -> Material.FIREWORK_ROCKET;
            case "FIREWORK_EFFECT" -> Material.FIREWORK_STAR;
            case "BANNER" -> Material.WHITE_BANNER;
            case "SPAWN_EGG" -> Material.PIG_SPAWN_EGG;
            case "CROSSBOW" -> Material.CROSSBOW;
            case "SUSPICIOUS_STEW" -> Material.SUSPICIOUS_STEW;
            case "COMPASS" -> Material.COMPASS;
            case "BUNDLE" -> Material.BUNDLE;
            default -> Material.STONE;
        };
        return m;
    }

    // ----- Attribute modifiers (the minecraft:attribute_modifiers component)

    private static final String MODIFIERS = "minecraft:attribute_modifiers";

    static String operation(org.bukkit.attribute.AttributeModifier.Operation op) {
        return switch (op) {
            case ADD_NUMBER -> "add_value";
            case ADD_SCALAR -> "add_multiplied_base";
            case MULTIPLY_SCALAR_1 -> "add_multiplied_total";
        };
    }

    static org.bukkit.attribute.AttributeModifier.Operation operation(Object name) {
        return switch (String.valueOf(name)) {
            case "add_multiplied_base" -> org.bukkit.attribute.AttributeModifier.Operation.ADD_SCALAR;
            case "add_multiplied_total" -> org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1;
            default -> org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER;
        };
    }

    /** The modifiers of the component, in order (older form: {@code {modifiers:[...]}}). */
    private List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> modifiers() {
        return modifiers(unhandledTags.get(MODIFIERS));
    }

    /**
     * The default attribute modifiers of an item type (its {@code minecraft:attribute_modifiers}
     * component), for {@code ItemType.getDefaultAttributeModifiers}; slot null for all of them.
     */
    public static com.google.common.collect.Multimap<
                    org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            defaultModifiers(NamespacedKey item, org.bukkit.inventory.EquipmentSlot slot) {
        org.openbukkit.jvm.Native.scratch();
        long stack = Api.stack("{id:" + Snbt.quote(item.toString()) + ",count:1}");
        String component;
        try {
            component = org.openbukkit.jvm.Native.readString(buf -> org.openbukkit.abi.SoulItems.component(
                    org.openbukkit.jvm.Native.plugin,
                    stack,
                    org.openbukkit.jvm.Native.scratchKept().str(MODIFIERS),
                    buf));
        } finally {
            Api.release(stack);
        }
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all =
                component != null ? modifiers(Snbt.parse(component)) : new ArrayList<>();
        if (slot != null) {
            all.removeIf(e -> !e.getValue().getSlotGroup().test(slot));
        }
        return multimap(all);
    }

    private static List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> modifiers(
            Object v) {
        if (v instanceof Map<?, ?> m) {
            v = m.get("modifiers");
        }
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> out = new ArrayList<>();
        if (!(v instanceof List<?> l)) {
            return out;
        }
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> e)) {
                continue;
            }
            NamespacedKey type = NamespacedKey.fromString(String.valueOf(e.get("type")));
            NamespacedKey id = NamespacedKey.fromString(String.valueOf(e.get("id")));
            org.bukkit.attribute.Attribute attribute = type == null ? null : Registry.ATTRIBUTE.get(type);
            if (attribute == null || id == null) {
                continue;
            }
            org.bukkit.inventory.EquipmentSlotGroup slot = e.get("slot") == null
                    ? null
                    : org.bukkit.inventory.EquipmentSlotGroup.getByName(String.valueOf(e.get("slot")));
            out.add(Map.entry(
                    attribute,
                    new org.bukkit.attribute.AttributeModifier(
                            id,
                            e.get("amount") instanceof Number n ? n.doubleValue() : 0,
                            operation(e.get("operation")),
                            slot == null ? org.bukkit.inventory.EquipmentSlotGroup.ANY : slot)));
        }
        return out;
    }

    private void modifiers(
            List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all) {
        if (all.isEmpty()) {
            unhandledTags.remove(MODIFIERS);
            return;
        }
        List<Object> l = new ArrayList<>();
        for (var e : all) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", e.getKey().getKey().toString());
            m.put("id", e.getValue().getKey().toString());
            m.put("amount", e.getValue().getAmount());
            m.put("operation", operation(e.getValue().getOperation()));
            m.put("slot", e.getValue().getSlotGroup().toString());
            l.add(m);
        }
        unhandledTags.put(MODIFIERS, l);
    }

    private static com.google.common.collect.Multimap<
                    org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            multimap(List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all) {
        com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier> out =
                com.google.common.collect.LinkedHashMultimap.create();
        all.forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    @Override
    public boolean hasAttributeModifiers() {
        return !modifiers().isEmpty();
    }

    @Override
    public com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            getAttributeModifiers() {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        return all.isEmpty() ? null : multimap(all);
    }

    @Override
    public com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
            getAttributeModifiers(org.bukkit.inventory.EquipmentSlot slot) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        all.removeIf(e -> !e.getValue().getSlotGroup().test(slot));
        return multimap(all);
    }

    @Override
    public java.util.Collection<org.bukkit.attribute.AttributeModifier> getAttributeModifiers(
            org.bukkit.attribute.Attribute attribute) {
        List<org.bukkit.attribute.AttributeModifier> out = new ArrayList<>();
        modifiers().stream().filter(e -> e.getKey().equals(attribute)).forEach(e -> out.add(e.getValue()));
        return out.isEmpty() ? null : out;
    }

    @Override
    public boolean addAttributeModifier(
            org.bukkit.attribute.Attribute attribute, org.bukkit.attribute.AttributeModifier modifier) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        for (var e : all) {
            if (e.getKey().equals(attribute) && e.getValue().getKey().equals(modifier.getKey())) {
                throw new IllegalArgumentException(
                        "Cannot register AttributeModifier. Modifier is already applied! " + modifier);
            }
        }
        all.add(Map.entry(attribute, modifier));
        modifiers(all);
        return true;
    }

    @Override
    public void setAttributeModifiers(
            com.google.common.collect.Multimap<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>
                    modifiers) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = new ArrayList<>();
        if (modifiers != null) {
            modifiers.forEach((a, m) -> all.add(Map.entry(a, m)));
        }
        modifiers(all);
    }

    @Override
    public boolean removeAttributeModifier(org.bukkit.attribute.Attribute attribute) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        boolean removed = all.removeIf(e -> e.getKey().equals(attribute));
        modifiers(all);
        return removed;
    }

    @Override
    public boolean removeAttributeModifier(org.bukkit.inventory.EquipmentSlot slot) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        boolean removed = all.removeIf(e -> e.getValue().getSlotGroup().test(slot));
        modifiers(all);
        return removed;
    }

    @Override
    public boolean removeAttributeModifier(
            org.bukkit.attribute.Attribute attribute, org.bukkit.attribute.AttributeModifier modifier) {
        List<Map.Entry<org.bukkit.attribute.Attribute, org.bukkit.attribute.AttributeModifier>> all = modifiers();
        boolean removed = all.removeIf(
                e -> e.getKey().equals(attribute) && e.getValue().getKey().equals(modifier.getKey()));
        modifiers(all);
        return removed;
    }

    // ----- BlockStateMeta (shields: their banner; block entity items: the state they place)

    public boolean hasBlockState() {
        if (type == Material.SHIELD) {
            return unhandledTags.containsKey(VBannerState.BASE_COLOR)
                    || unhandledTags.containsKey(VBannerState.PATTERNS);
        }
        return unhandledTags.containsKey(VTileKinds.BLOCK_ENTITY_DATA)
                || unhandledTags.containsKey(VTileKinds.CONTAINER);
    }

    public org.bukkit.block.BlockState getBlockState() {
        if (type == Material.SHIELD) {
            return VBannerState.of(unhandledTags);
        }
        VTileState state = VTileKinds.ofItem(type, unhandledTags);
        if (state == null) {
            throw new IllegalStateException("Missing blockState for " + type);
        }
        return state;
    }

    public void setBlockState(org.bukkit.block.BlockState state) {
        if (type == Material.SHIELD && state instanceof VBannerState banner) {
            banner.writeTo(unhandledTags);
        } else if (type != Material.SHIELD && state instanceof VTileState tile) {
            VTileKinds.toItem(tile, unhandledTags);
        } else {
            throw new IllegalArgumentException("Invalid blockState for " + type);
        }
    }

    public void clearBlockState() {
        unhandledTags.remove(VBannerState.BASE_COLOR);
        unhandledTags.remove(VBannerState.PATTERNS);
        unhandledTags.remove(VTileKinds.BLOCK_ENTITY_DATA);
        unhandledTags.remove(VTileKinds.CONTAINER);
    }

    @Override
    public VItemMeta clone() {
        VItemMeta m = create(type);
        m.copyFrom(this);
        return m;
    }

    void copyFrom(VItemMeta o) {
        displayName = o.displayName;
        itemName = o.itemName;
        lore = o.lore == null ? null : new ArrayList<>(o.lore);
        enchants.clear();
        enchants.putAll(o.enchants);
        flags.clear();
        flags.addAll(o.flags);
        unbreakable = o.unbreakable;
        modelData = o.modelData;
        damage = o.damage;
        maxDamage = o.maxDamage;
        repairCost = o.repairCost;
        glint = o.glint;
        maxStack = o.maxStack;
        hideTooltip = o.hideTooltip;
        data = o.data.copy();
        customData = new LinkedHashMap<>(o.customData);
        unhandledTags = new LinkedHashMap<>(o.unhandledTags);
    }

    /** True when it sets no component. */
    boolean isEmpty() {
        return toComponents().isEmpty();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VItemMeta m && Snbt.write(toComponents()).equals(Snbt.write(m.toComponents()));
    }

    @Override
    public int hashCode() {
        return Snbt.write(toComponents()).hashCode();
    }

    @Override
    public String toString() {
        // as Paper: the meta type and the serialized map
        Map<String, Object> map = serialize();
        return map.get("meta-type") + "_META:" + map;
    }

    // ----- Colours of dyed leather and maps (LeatherArmorMeta, MapMeta)

    private String colorComponent() {
        if (this instanceof org.bukkit.inventory.meta.LeatherArmorMeta) {
            return "minecraft:dyed_color";
        }
        if (this instanceof org.bukkit.inventory.meta.MapMeta) {
            return "minecraft:map_color";
        }
        throw new UnsupportedOperationException("Open Bukkit Layer: "
                + getClass().getInterfaces()[0].getSimpleName() + ".getColor is not implemented yet");
    }

    private static Integer rgb(Object v) {
        if (v instanceof Number n) {
            return n.intValue();
        }
        return v instanceof Map<?, ?> m && m.get("rgb") instanceof Number n ? n.intValue() : null;
    }

    public org.bukkit.Color getColor() {
        Integer rgb = rgb(unhandledTags.get(colorComponent()));
        if (rgb == null) {
            return this instanceof org.bukkit.inventory.meta.LeatherArmorMeta
                    ? org.bukkit.Color.fromRGB(0xA06540)
                    : null;
        }
        return org.bukkit.Color.fromRGB(rgb & 0xFFFFFF);
    }

    public void setColor(org.bukkit.Color color) {
        String key = colorComponent();
        if (color == null) {
            unhandledTags.remove(key);
        } else {
            unhandledTags.put(key, color.asRGB());
        }
    }

    public boolean isDyed() {
        return unhandledTags.containsKey(colorComponent());
    }

    public boolean hasColor() {
        return unhandledTags.containsKey(colorComponent());
    }
}
