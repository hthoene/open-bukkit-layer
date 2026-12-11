// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.world.flag;

import java.util.LinkedHashSet;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.FeatureFlag;
import org.bukkit.Keyed;
import org.openbukkit.NmsMode;

/**
 * Paper's feature flag provider ({@code FeatureDependant.requiredFeatures()}) and its bridge
 * between Bukkit's feature flags and Mojang's. The features game rules, entity, item and block
 * types and potions need come from Mojang's registries, so only with NMS mode; plugins that use
 * them (Worlds) reach Minecraft's internals anyway.
 */
public final class PaperFeatureFlagProviderImpl implements FeatureFlagProvider {
    public PaperFeatureFlagProviderImpl() {}

    @Override
    public Set<FeatureFlag> requiredFeatures(FeatureDependant dependant) {
        if (!NmsMode.running()) {
            throw new UnsupportedOperationException(
                    "Open Bukkit Layer: FeatureDependant.requiredFeatures needs Minecraft's "
                            + "registries (NMS mode), which this server has not started");
        }
        return Mojang.requiredFeatures(dependant);
    }

    /** What reads Mojang's registries: loaded only with NMS mode (its types are absent without). */
    private static final class Mojang {
        private Mojang() {}

        static Set<FeatureFlag> requiredFeatures(FeatureDependant dependant) {
            net.minecraft.core.Registry<?> registry = switch (dependant) {
                case org.bukkit.GameRule<?> g -> net.minecraft.core.registries.BuiltInRegistries.GAME_RULE;
                case org.bukkit.entity.EntityType t -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
                case org.bukkit.inventory.ItemType t -> net.minecraft.core.registries.BuiltInRegistries.ITEM;
                case org.bukkit.block.BlockType t -> net.minecraft.core.registries.BuiltInRegistries.BLOCK;
                case org.bukkit.potion.PotionType t -> net.minecraft.core.registries.BuiltInRegistries.POTION;
                default -> null;
            };
            if (registry == null || !(dependant instanceof Keyed keyed)) {
                throw new UnsupportedOperationException(
                        "Open Bukkit Layer: required features of " + dependant + " are not known");
            }
            org.bukkit.NamespacedKey key = keyed.getKey();
            Object value = registry.getValue(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(key.getNamespace(), key.getKey()));
            if (!(value instanceof net.minecraft.world.flag.FeatureElement element)) {
                throw new IllegalArgumentException("Minecraft has no " + key);
            }
            return fromNms(element.requiredFeatures());
        }
    }

    /** Bukkit's flags of a set of Mojang's, by their names; flags Bukkit does not know are left out. */
    public static Set<FeatureFlag> fromNms(net.minecraft.world.flag.FeatureFlagSet flags) {
        NmsMode.require("PaperFeatureFlagProviderImpl.fromNms");
        Set<FeatureFlag> out = new LinkedHashSet<>();
        for (net.minecraft.resources.Identifier id : net.minecraft.world.flag.FeatureFlags.REGISTRY.toNames(flags)) {
            FeatureFlag flag = FeatureFlag.ALL_FLAGS.value(Key.key(id.getNamespace(), id.getPath()));
            if (flag != null) {
                out.add(flag);
            }
        }
        return out;
    }
}
