// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.registry;

import dev.soulshale.bukkit.Impl;
import dev.soulshale.jvm.Native;
import java.lang.invoke.MethodHandle;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameEvent;
import org.bukkit.GameRule;
import org.bukkit.MusicInstrument;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.generator.structure.Structure;
import org.bukkit.generator.structure.StructureType;
import org.bukkit.potion.PotionEffectType;

/**
 * Registry entries of the abstract-class types (enchantments, effects, game rules, ...): a key and
 * a translation key; every other method throws naming itself (through {@link Impl}).
 */
final class KeyedClasses {
    private KeyedClasses() {}

    private static final Map<Class<?>, Class<?>> BASES = Map.of(
            Enchantment.class, Ench.class,
            PotionEffectType.class, Effect.class,
            GameRule.class, Rule.class,
            GameEvent.class, Event.class,
            Structure.class, Struct.class,
            StructureType.class, StructType.class,
            MusicInstrument.class, Instrument.class);
    private static final Map<Class<?>, MethodHandle> NEW = new ConcurrentHashMap<>();

    static Object create(Class<?> type, NamespacedKey key, String kind) {
        Class<?> base = BASES.get(type);
        if (base == null) {
            return null;
        }
        MethodHandle ctor = NEW.computeIfAbsent(base, b -> Impl.constructor(b, NamespacedKey.class, String.class));
        try {
            return ctor.invoke(key, KeyedStandIn.translationKey(kind.equals("mob_effect") ? "effect" : kind, key));
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** Vanilla keys whose old Bukkit constant name is not the key's path (Enchantment, PotionEffectType fields before 1.20.5). */
    private static final Map<String, String> ENCHANTMENT_NAMES = Map.ofEntries(
            Map.entry("protection", "PROTECTION_ENVIRONMENTAL"), Map.entry("fire_protection", "PROTECTION_FIRE"),
            Map.entry("feather_falling", "PROTECTION_FALL"), Map.entry("blast_protection", "PROTECTION_EXPLOSIONS"),
            Map.entry("projectile_protection", "PROTECTION_PROJECTILE"), Map.entry("respiration", "OXYGEN"),
            Map.entry("aqua_affinity", "WATER_WORKER"), Map.entry("sharpness", "DAMAGE_ALL"), Map.entry("smite", "DAMAGE_UNDEAD"),
            Map.entry("bane_of_arthropods", "DAMAGE_ARTHROPODS"), Map.entry("looting", "LOOT_BONUS_MOBS"),
            Map.entry("efficiency", "DIG_SPEED"), Map.entry("unbreaking", "DURABILITY"), Map.entry("fortune", "LOOT_BONUS_BLOCKS"),
            Map.entry("power", "ARROW_DAMAGE"), Map.entry("punch", "ARROW_KNOCKBACK"), Map.entry("flame", "ARROW_FIRE"),
            Map.entry("infinity", "ARROW_INFINITE"), Map.entry("luck_of_the_sea", "LUCK"), Map.entry("sweeping_edge", "SWEEPING_EDGE"));
    private static final Map<String, String> EFFECT_NAMES = Map.ofEntries(
            Map.entry("slowness", "SLOW"), Map.entry("haste", "FAST_DIGGING"), Map.entry("mining_fatigue", "SLOW_DIGGING"),
            Map.entry("strength", "INCREASE_DAMAGE"), Map.entry("instant_health", "HEAL"), Map.entry("instant_damage", "HARM"),
            Map.entry("jump_boost", "JUMP"), Map.entry("nausea", "CONFUSION"), Map.entry("resistance", "DAMAGE_RESISTANCE"));

    /** The definition of a data-driven registry entry from the data packs; empty when the server has none. */
    static com.google.gson.JsonObject definition(String registry, NamespacedKey key) {
        var s = Native.scratch();
        java.lang.foreign.MemorySegment r = s.str(registry);
        java.lang.foreign.MemorySegment entry = s.str(key.toString());
        try {
            String json = Native.readString(buf -> dev.soulshale.jvm.abi.SsData.registry_entry(Native.plugin, r, entry, buf));
            if (json != null && com.google.gson.JsonParser.parseString(json) instanceof com.google.gson.JsonObject o) {
                return o;
            }
        } catch (RuntimeException e) {
            // an older server or a broken entry: empty
        }
        return new com.google.gson.JsonObject();
    }

    static String legacyName(NamespacedKey key, Map<String, String> names) {
        String name = key.getNamespace().equals(NamespacedKey.MINECRAFT) ? names.get(key.getKey()) : null;
        return name != null ? name : key.getKey().toUpperCase(java.util.Locale.ROOT).replace('/', '_').replace('.', '_');
    }

    public abstract static class Ench extends Enchantment {
        private final NamespacedKey key;
        private final String tk;

        protected Ench(NamespacedKey key, String tk) {
            this.key = key;
            this.tk = tk;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        @Override
        public String translationKey() {
            return tk;
        }

        @Override
        public String getTranslationKey() {
            return tk;
        }

        @Override
        public String toString() {
            return "Enchantment{" + key + "}";
        }

        /** The name of the old Bukkit constant for a Vanilla enchantment, else the key's path in upper case. */
        @Override
        @SuppressWarnings("deprecation")
        public String getName() {
            return KeyedClasses.legacyName(key, ENCHANTMENT_NAMES);
        }

        @Override
        public int getStartLevel() {
            return 1;
        }

        @Override
        public boolean isCursed() {
            return VTag.has("minecraft:enchantment", "minecraft:curse", key);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isTreasure() {
            return VTag.has("minecraft:enchantment", "minecraft:treasure", key);
        }

        @Override
        public boolean isTradeable() {
            return VTag.has("minecraft:enchantment", "minecraft:tradeable", key);
        }

        @Override
        public boolean isDiscoverable() {
            return VTag.has("minecraft:enchantment", "minecraft:on_random_loot", key);
        }

        // ----- The entry's definition from the data packs (registry_entry)

        private volatile com.google.gson.JsonObject definition;

        private com.google.gson.JsonObject definition() {
            com.google.gson.JsonObject d = definition;
            if (d == null) {
                d = new com.google.gson.JsonObject();
                var s = Native.scratch();
                java.lang.foreign.MemorySegment registry = s.str("minecraft:enchantment");
                java.lang.foreign.MemorySegment entry = s.str(key.toString());
                try {
                    String json = Native.readString(buf -> dev.soulshale.jvm.abi.SsData.registry_entry(Native.plugin, registry, entry, buf));
                    if (json != null && com.google.gson.JsonParser.parseString(json) instanceof com.google.gson.JsonObject o) {
                        d = o;
                    }
                } catch (RuntimeException e) {
                    // an older server or a broken entry: the defaults below
                }
                definition = d;
            }
            return d;
        }

        private int integer(String field, int fallback) {
            com.google.gson.JsonElement e = definition().get(field);
            return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : fallback;
        }

        /** {@code Enchantment.Cost.calculate}: base plus the increase per level above the first. */
        private int cost(String field, int level) {
            com.google.gson.JsonElement e = definition().get(field);
            if (e == null || !e.isJsonObject()) {
                return 0;
            }
            com.google.gson.JsonObject o = e.getAsJsonObject();
            int base = o.has("base") ? o.get("base").getAsInt() : 0;
            int per = o.has("per_level_above_first") ? o.get("per_level_above_first").getAsInt() : 0;
            return base + per * (level - 1);
        }

        /** Whether a holder set field (an id, a list of ids or a {@code #tag}) of the definition holds an entry. */
        private boolean holds(String field, String registry, NamespacedKey entry) {
            com.google.gson.JsonElement e = definition().get(field);
            if (e == null) {
                return false;
            }
            if (e.isJsonArray()) {
                for (com.google.gson.JsonElement x : e.getAsJsonArray()) {
                    if (entry.toString().equals(NamespacedKey.fromString(x.getAsString()) + "")) {
                        return true;
                    }
                }
                return false;
            }
            String v = e.getAsString();
            return v.startsWith("#") ? VTag.has(registry, v.substring(1), entry)
                    : entry.toString().equals(NamespacedKey.fromString(v) + "");
        }

        @Override
        public int getMaxLevel() {
            return integer("max_level", 1);
        }

        @Override
        public int getWeight() {
            return integer("weight", 1);
        }

        @Override
        public int getAnvilCost() {
            return integer("anvil_cost", 1);
        }

        @Override
        public int getMinModifiedCost(int level) {
            return cost("min_cost", level);
        }

        @Override
        public int getMaxModifiedCost(int level) {
            return cost("max_cost", level);
        }

        /** {@code Enchantment.areCompatible} negated: the same enchantment or one of the other's exclusive set. */
        @Override
        public boolean conflictsWith(Enchantment other) {
            if (other == null) {
                return false;
            }
            if (other.getKey().equals(key)) {
                return true;
            }
            return holds("exclusive_set", "minecraft:enchantment", other.getKey())
                    || other instanceof Ench o && o.holds("exclusive_set", "minecraft:enchantment", key);
        }

        @Override
        public boolean canEnchantItem(org.bukkit.inventory.ItemStack item) {
            return item != null && holds("supported_items", "minecraft:item", item.getType().getKey());
        }

        @Override
        public java.util.Set<org.bukkit.inventory.EquipmentSlotGroup> getActiveSlotGroups() {
            java.util.Set<org.bukkit.inventory.EquipmentSlotGroup> out = new java.util.HashSet<>();
            com.google.gson.JsonElement e = definition().get("slots");
            if (e != null && e.isJsonArray()) {
                for (com.google.gson.JsonElement x : e.getAsJsonArray()) {
                    org.bukkit.inventory.EquipmentSlotGroup g = org.bukkit.inventory.EquipmentSlotGroup.getByName(x.getAsString());
                    if (g != null) {
                        out.add(g);
                    }
                }
            }
            return out;
        }

        /** The enchantment's description from its definition (the translated name). */
        @Override
        public net.kyori.adventure.text.Component description() {
            com.google.gson.JsonElement e = definition().get("description");
            return e == null || e.isJsonNull() ? net.kyori.adventure.text.Component.translatable(tk)
                    : net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().deserializeFromTree(e);
        }

        /**
         * Vanilla's {@code Enchantment.getFullname}: the description in red for a curse, else gray
         * (where it has no colour of its own), with the level unless both it and the maximum are 1.
         */
        @Override
        public net.kyori.adventure.text.Component displayName(int level) {
            net.kyori.adventure.text.Component name = description().colorIfAbsent(isCursed()
                    ? net.kyori.adventure.text.format.NamedTextColor.RED : net.kyori.adventure.text.format.NamedTextColor.GRAY);
            if (level != 1 || getMaxLevel() != 1) {
                name = name.append(net.kyori.adventure.text.Component.space())
                        .append(net.kyori.adventure.text.Component.translatable("enchantment.level." + level));
            }
            return name;
        }

        @Override
        public io.papermc.paper.registry.set.RegistryKeySet<org.bukkit.inventory.ItemType> getSupportedItems() {
            return VRegistry.holderSet(io.papermc.paper.registry.RegistryKey.ITEM, definition().get("supported_items"));
        }

        /** The items it is primary for; null when the definition names none (then the supported items are). */
        @Override
        public io.papermc.paper.registry.set.RegistryKeySet<org.bukkit.inventory.ItemType> getPrimaryItems() {
            com.google.gson.JsonElement e = definition().get("primary_items");
            return e == null ? null : VRegistry.holderSet(io.papermc.paper.registry.RegistryKey.ITEM, e);
        }

        @Override
        public io.papermc.paper.registry.set.RegistryKeySet<Enchantment> getExclusiveWith() {
            return VRegistry.holderSet(io.papermc.paper.registry.RegistryKey.ENCHANTMENT, definition().get("exclusive_set"));
        }
    }

    public abstract static class Effect extends PotionEffectType {
        private final NamespacedKey key;
        private final String tk;

        protected Effect(NamespacedKey key, String tk) {
            this.key = key;
            this.tk = tk;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        @Override
        public String translationKey() {
            return tk;
        }

        @Override
        public String getTranslationKey() {
            return tk;
        }

        @Override
        public String toString() {
            return "PotionEffectType{" + key + "}";
        }

        /** The name of the old Bukkit constant for a Vanilla effect, else the key's path in upper case. */
        @Override
        @SuppressWarnings("deprecation")
        public String getName() {
            return KeyedClasses.legacyName(key, EFFECT_NAMES);
        }

        /** The legacy numeric id: the position in the effect registry, from 1. */
        @Override
        @SuppressWarnings("deprecation")
        public int getId() {
            int i = 1;
            for (PotionEffectType t : org.bukkit.Registry.EFFECT) {
                if (t.getKey().equals(key)) {
                    return i;
                }
                i++;
            }
            return -1;
        }

        /** Vanilla's harmful and neutral effects (MobEffectCategory, defined in Mojang's code); the others are beneficial. */
        private static final java.util.Set<String> HARMFUL = java.util.Set.of("slowness", "mining_fatigue", "instant_damage",
                "nausea", "blindness", "hunger", "weakness", "poison", "wither", "levitation", "unluck", "darkness",
                "wind_charged", "weaving", "oozing", "infested");
        private static final java.util.Set<String> NEUTRAL = java.util.Set.of("glowing", "bad_omen", "trial_omen", "raid_omen");

        @Override
        public org.bukkit.potion.PotionEffectTypeCategory getCategory() {
            String path = key.getNamespace().equals(NamespacedKey.MINECRAFT) ? key.getKey() : "";
            return HARMFUL.contains(path) ? org.bukkit.potion.PotionEffectTypeCategory.HARMFUL
                    : NEUTRAL.contains(path) ? org.bukkit.potion.PotionEffectTypeCategory.NEUTRAL
                    : org.bukkit.potion.PotionEffectTypeCategory.BENEFICIAL;
        }

        @Override
        public Category getEffectCategory() {
            return Category.valueOf(getCategory().name());
        }

        @Override
        public boolean isInstant() {
            return key.getNamespace().equals(NamespacedKey.MINECRAFT)
                    && (key.getKey().equals("instant_health") || key.getKey().equals("instant_damage") || key.getKey().equals("saturation"));
        }

        /** A new effect of this type; instant effects last one tick. */
        @Override
        public org.bukkit.potion.PotionEffect createEffect(int duration, int amplifier) {
            return new org.bukkit.potion.PotionEffect(this, isInstant() ? 1 : duration, amplifier);
        }

        /** Durations are no longer scaled per effect type (Bukkit's legacy modifier, 1 for every type as on Paper). */
        @Override
        @SuppressWarnings("deprecation")
        public double getDurationModifier() {
            return 1.0;
        }
    }

    public abstract static class Rule<T> extends GameRule<T> {
        private final NamespacedKey key;
        private final String tk;

        protected Rule(NamespacedKey key, String tk) {
            this.key = key;
            this.tk = tk;
        }

        @Override
        public String getName() {
            return key.getKey();
        }

        /** Boolean or Integer, from the server's current value. */
        @Override
        @SuppressWarnings("unchecked")
        public Class<T> getType() {
            java.util.List<org.bukkit.World> worlds = org.bukkit.Bukkit.getWorlds();
            String text = worlds.isEmpty() ? null : worlds.get(0).getGameRuleValue(key.getKey());
            String value = text == null ? "" : text.strip();
            return (Class<T>) (value.equals("true") || value.equals("false") ? Boolean.class : Integer.class);
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        @Override
        public String translationKey() {
            return tk;
        }
    }

    public abstract static class Event extends GameEvent {
        private final NamespacedKey key;

        protected Event(NamespacedKey key, String tk) {
            this.key = key;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }
    }

    public abstract static class Struct extends Structure {
        private final NamespacedKey key;

        protected Struct(NamespacedKey key, String tk) {
            this.key = key;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        /** The structure's type from its definition ({@code worldgen/structure}: {@code "type"}). */
        @Override
        public StructureType getStructureType() {
            com.google.gson.JsonElement t = definition("minecraft:worldgen/structure", key).get("type");
            NamespacedKey type = t != null && t.isJsonPrimitive() ? NamespacedKey.fromString(t.getAsString()) : null;
            StructureType out = type == null ? null : org.bukkit.Registry.STRUCTURE_TYPE.get(type);
            if (out == null) {
                throw new IllegalStateException("Soulshale: the structure " + key + " has no known type");
            }
            return out;
        }
    }

    public abstract static class StructType extends StructureType {
        private final NamespacedKey key;

        protected StructType(NamespacedKey key, String tk) {
            this.key = key;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }
    }

    public abstract static class Instrument extends MusicInstrument {
        private final NamespacedKey key;
        private final String tk;

        protected Instrument(NamespacedKey key, String tk) {
            this.key = key;
            this.tk = tk;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        @Override
        public String translationKey() {
            return tk;
        }

        private com.google.gson.JsonObject definition() {
            return KeyedClasses.definition("minecraft:instrument", key);
        }

        /** How long the horn sounds, in seconds ({@code use_duration}). */
        @Override
        public float getDuration() {
            com.google.gson.JsonElement e = definition().get("use_duration");
            return e != null && e.isJsonPrimitive() ? e.getAsFloat() : 0;
        }

        /** How far the sound is heard, in blocks ({@code range}). */
        @Override
        public float getRange() {
            com.google.gson.JsonElement e = definition().get("range");
            return e != null && e.isJsonPrimitive() ? e.getAsFloat() : 0;
        }

        @Override
        public net.kyori.adventure.text.Component description() {
            com.google.gson.JsonElement e = definition().get("description");
            return e == null || e.isJsonNull() ? net.kyori.adventure.text.Component.translatable(tk)
                    : net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().deserializeFromTree(e);
        }

        /** The sound event: by id, or inline ({@code {"sound_id": ...}}). */
        @Override
        public org.bukkit.Sound getSound() {
            com.google.gson.JsonElement e = definition().get("sound_event");
            if (e != null && e.isJsonObject()) {
                e = e.getAsJsonObject().get("sound_id");
            }
            NamespacedKey k = e != null && e.isJsonPrimitive() ? NamespacedKey.fromString(e.getAsString()) : null;
            return k == null ? null : org.bukkit.Registry.SOUNDS.get(k);
        }
    }
}
