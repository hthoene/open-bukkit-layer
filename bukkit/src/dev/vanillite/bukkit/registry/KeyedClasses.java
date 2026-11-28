// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit.registry;

import dev.vanillite.bukkit.Impl;
import dev.vanillite.jvm.Native;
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

        @Override
        public boolean isInstant() {
            return key.getNamespace().equals(NamespacedKey.MINECRAFT)
                    && (key.getKey().equals("instant_health") || key.getKey().equals("instant_damage") || key.getKey().equals("saturation"));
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
            var s = Native.scratch();
            java.lang.foreign.MemorySegment buf = s.strBuf(256);
            String value = dev.vanillite.jvm.abi.Host.game_rule_get(Native.plugin, s.str(key.getKey()), buf)
                    == dev.vanillite.jvm.abi.Abi.status.OK ? Native.string(buf, true).strip() : "";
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
    }
}
