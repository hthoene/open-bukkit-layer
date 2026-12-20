// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.common.base.Function;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.tag.DamageTypeTags;

/**
 * The damage modifiers of an {@code EntityDamageEvent} the way the server reduces a hit after the
 * plugins saw it ({@code LivingEntity.hurtServer} and {@code actuallyHurt}): a helmet against
 * falling blocks, armour, the Resistance effect and absorption, each as a function of the damage
 * left before it, so that {@code getFinalDamage} tells what the entity takes and a changed base
 * damage moves them along. The protection of enchantments ({@code MAGIC}) is the one the server
 * reports with the event.
 */
final class DamageModifiers {
    private DamageModifiers() {}

    private static final Double ZERO = -0.0;
    private static final Function<Double, Double> NONE = d -> ZERO;

    /** Empty maps of the modifiers: copies of them skip looking up the enum's constants. */
    private static final EnumMap<DamageModifier, Double> EMPTY = new EnumMap<>(DamageModifier.class);

    private static final EnumMap<DamageModifier, Function<Double, Double>> EMPTY_FUNCTIONS =
            new EnumMap<>(DamageModifier.class);

    // Events keep the functions for setDamage. Only the stateless ones can be shared.
    private static final Map<DamageModifier, Function<Double, Double>> DEFAULTS =
            java.util.Collections.unmodifiableMap(functions(false, false, 0f, 0f, null, false, 0f, 0.0));
    private static final DamageModifier[] ORDER = DEFAULTS.keySet().toArray(DamageModifier[]::new);

    record Modifiers(Map<DamageModifier, Double> values, Map<DamageModifier, Function<Double, Double>> functions) {}

    /**
     * The modifiers of {@code amount} damage of {@code type} to {@code victim}, whose enchantments
     * protect it by {@code protection} ({@code EnchantmentHelper.getDamageProtection}).
     */
    static Modifiers of(LivingEntity victim, DamageType type, double amount, float protection) {
        boolean helmet = type != null && DamageTypeTags.DAMAGES_HELMET.isTagged(type) && hasHelmet(victim);
        boolean armor = type == null || !DamageTypeTags.BYPASSES_ARMOR.isTagged(type);
        float points = armor ? (float) value(victim, Attribute.ARMOR) : 0f;
        float toughness = armor ? (float) value(victim, Attribute.ARMOR_TOUGHNESS) : 0f;
        boolean effects = type == null || !DamageTypeTags.BYPASSES_EFFECTS.isTagged(type);
        PotionEffect resistance = effects && (type == null || !DamageTypeTags.BYPASSES_RESISTANCE.isTagged(type))
                ? effect(victim, PotionEffectType.RESISTANCE)
                : null;
        boolean enchants =
                effects && protection > 0f && (type == null || !DamageTypeTags.BYPASSES_ENCHANTMENTS.isTagged(type));
        double absorption = absorption(victim);
        var f = helmet || armor || resistance != null || enchants || absorption != 0.0
                ? functions(helmet, armor, points, toughness, resistance, enchants, protection, absorption)
                : DEFAULTS;
        EnumMap<DamageModifier, Double> v = new EnumMap<>(EMPTY);
        v.put(DamageModifier.BASE, amount);
        double left = amount;
        for (DamageModifier modifier : ORDER) {
            if (modifier == DamageModifier.BASE) {
                continue;
            }
            var function = f.get(modifier);
            Double reduction = function == NONE ? ZERO : function.apply(left);
            v.put(modifier, reduction);
            left += reduction;
        }
        return new Modifiers(v, f);
    }

    private static Map<DamageModifier, Function<Double, Double>> functions(
            boolean helmet,
            boolean armor,
            float points,
            float toughness,
            PotionEffect resistance,
            boolean enchants,
            float protection,
            double absorption) {
        EnumMap<DamageModifier, Function<Double, Double>> f = new EnumMap<>(EMPTY_FUNCTIONS);
        // setDamage starts at the base amount and adds each function's result, including BASE.
        f.put(DamageModifier.BASE, NONE);
        f.put(DamageModifier.HARD_HAT, helmet ? d -> -(d - (double) ((float) (double) d * 0.75f)) : NONE);
        f.put(DamageModifier.BLOCKING, NONE);
        f.put(DamageModifier.ARMOR, armor ? d -> -(d - afterArmor((float) (double) d, points, toughness)) : NONE);
        f.put(
                DamageModifier.RESISTANCE,
                resistance == null ? NONE : d -> -(d - afterResistance((float) (double) d, resistance.getAmplifier())));
        f.put(
                DamageModifier.MAGIC,
                enchants ? d -> d <= 0 ? -0.0 : -(d - afterProtection((float) (double) d, protection)) : NONE);
        f.put(DamageModifier.ABSORPTION, d -> -Math.max(d - Math.max(d - absorption, 0.0), 0.0));
        return f;
    }

    /** {@code CombatRules.getDamageAfterAbsorb}. */
    static double afterArmor(float damage, float armor, float toughness) {
        float f = 2.0f + toughness / 4.0f;
        float g = Math.clamp(armor - damage / f, armor * 0.2f, 20.0f);
        return damage * (1.0f - g / 25.0f);
    }

    /** {@code getDamageAfterMagicAbsorb}: Resistance takes a fifth per level. */
    static double afterResistance(float damage, int amplifier) {
        int i = (amplifier + 1) * 5;
        return Math.max(damage * (25 - i) / 25.0f, 0.0f);
    }

    /** {@code CombatRules.getDamageAfterMagicAbsorb}: each point of protection takes 4 %, at most 20 points. */
    static double afterProtection(float damage, float protection) {
        float f = Math.clamp(protection, 0.0f, 20.0f);
        return damage * (1.0f - f / 25.0f);
    }

    private static boolean hasHelmet(LivingEntity victim) {
        try {
            EntityEquipment eq = victim.getEquipment();
            return eq != null && !eq.getHelmet().isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static double value(LivingEntity victim, Attribute attribute) {
        try {
            AttributeInstance a = VEntity.attributeQuiet(victim, attribute);
            return a == null ? 0.0 : a.getValue();
        } catch (RuntimeException e) {
            return 0.0;
        }
    }

    private static PotionEffect effect(LivingEntity victim, PotionEffectType type) {
        try {
            return victim.getPotionEffect(type);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double absorption(LivingEntity victim) {
        try {
            return victim.getAbsorptionAmount();
        } catch (RuntimeException e) {
            return 0.0;
        }
    }
}
