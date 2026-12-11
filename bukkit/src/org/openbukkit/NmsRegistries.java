// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.List;
import org.openbukkit.abi.*;
import org.openbukkit.nms.Nms;

/** NMS mode: values of Mojang's registries for the API (registry entries, entity classes, potions) and NBT tags. */
final class NmsRegistries {
    private NmsRegistries() {}

    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Registry<Object> registry(String registry) {
        return (net.minecraft.core.Registry<Object>) (Object) Nms.registries()
                .lookupOrThrow(net.minecraft.resources.ResourceKey.createRegistryKey(Nms.id("minecraft", registry)));
    }

    static Object registryValue(String registry, org.bukkit.NamespacedKey key) {
        return registry(registry).getValue(Nms.id(key.getNamespace(), key.getKey()));
    }

    static Object registryHolder(String registry, org.bukkit.NamespacedKey key) {
        var r = registry(registry);
        return r.get(net.minecraft.resources.ResourceKey.create(r.key(), Nms.id(key.getNamespace(), key.getKey())))
                .orElse(null);
    }

    static org.bukkit.NamespacedKey registryKey(String registry, Object value) {
        net.minecraft.resources.Identifier id = registry(registry).getKey(value);
        return id == null ? null : new org.bukkit.NamespacedKey(id.getNamespace(), id.getPath());
    }

    static Object registries() {
        return Nms.registries();
    }

    static Class<?> entityClass(Class<?> bukkit) {
        for (org.bukkit.entity.EntityType t : org.bukkit.entity.EntityType.values()) {
            if (t.getEntityClass() == bukkit && t != org.bukkit.entity.EntityType.UNKNOWN) {
                Class<?> c = Nms.entityClass(t.getKey().toString());
                if (c != null) {
                    return c;
                }
            }
        }
        return null;
    }

    static org.bukkit.potion.PotionType.InternalPotionData potionData(org.bukkit.NamespacedKey key) {
        var potion = (net.minecraft.world.item.alchemy.Potion) registryValue("potion", key);
        if (potion == null) {
            throw new IllegalArgumentException("unknown potion " + key);
        }
        List<org.bukkit.potion.PotionEffect> effects = new ArrayList<>();
        boolean instant = !potion.getEffects().isEmpty();
        for (var e : potion.getEffects()) {
            org.bukkit.NamespacedKey type =
                    registryKey("mob_effect", e.getEffect().value());
            effects.add(new org.bukkit.potion.PotionEffect(
                    org.bukkit.Registry.EFFECT.get(type),
                    e.getDuration(),
                    e.getAmplifier(),
                    e.isAmbient(),
                    e.isVisible(),
                    e.showIcon()));
            instant &= e.getEffect().value().isInstantaneous();
        }
        boolean upgradeable = !key.getKey().startsWith("strong_")
                && !key.getKey().startsWith("long_")
                && registryValue("potion", new org.bukkit.NamespacedKey(key.getNamespace(), "strong_" + key.getKey()))
                        != null;
        boolean extendable = !key.getKey().startsWith("strong_")
                && !key.getKey().startsWith("long_")
                && registryValue("potion", new org.bukkit.NamespacedKey(key.getNamespace(), "long_" + key.getKey()))
                        != null;
        boolean isInstant = instant;
        List<org.bukkit.potion.PotionEffect> list = List.copyOf(effects);
        return new org.bukkit.potion.PotionType.InternalPotionData() {
            @Override
            public org.bukkit.potion.PotionEffectType getEffectType() {
                return list.isEmpty() ? null : list.getFirst().getType();
            }

            @Override
            public List<org.bukkit.potion.PotionEffect> getPotionEffects() {
                return list;
            }

            @Override
            public boolean isInstant() {
                return isInstant;
            }

            @Override
            public boolean isUpgradeable() {
                return upgradeable;
            }

            @Override
            public boolean isExtendable() {
                return extendable;
            }

            @Override
            public int getMaxLevel() {
                return upgradeable ? 2 : 1;
            }
        };
    }

    static Object tag(String snbt) {
        return org.openbukkit.nms.Values.tag(snbt);
    }
}
