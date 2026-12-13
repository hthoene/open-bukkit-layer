// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.BeaconInventory;
import org.bukkit.inventory.view.BeaconView;
import org.bukkit.potion.PotionEffectType;

/**
 * Compatibility name of the Bukkit view of one of Mojang's beacon menus that a plugin runs (NMS
 * mode): plugins make the views of their own beacon menus with it (InventoryFramework). The tier
 * and the effects are the menu's data slots.
 */
public class CraftBeaconView extends CraftInventoryView implements BeaconView {
    public CraftBeaconView(
            HumanEntity player, BeaconInventory viewing, net.minecraft.world.inventory.BeaconMenu container) {
        super(player, viewing, container);
    }

    private net.minecraft.world.inventory.BeaconMenu beacon() {
        return (net.minecraft.world.inventory.BeaconMenu) getHandle();
    }

    @Override
    public BeaconInventory getTopInventory() {
        return (BeaconInventory) super.getTopInventory();
    }

    @Override
    public int getTier() {
        return beacon().getLevels();
    }

    @Override
    public PotionEffectType getPrimaryEffect() {
        return bukkit(beacon().getPrimaryEffect());
    }

    @Override
    public PotionEffectType getSecondaryEffect() {
        return bukkit(beacon().getSecondaryEffect());
    }

    @Override
    public void setPrimaryEffect(PotionEffectType effect) {
        beacon().setData(1, net.minecraft.world.inventory.BeaconMenu.encodeEffect(mojang(effect)));
    }

    @Override
    public void setSecondaryEffect(PotionEffectType effect) {
        beacon().setData(2, net.minecraft.world.inventory.BeaconMenu.encodeEffect(mojang(effect)));
    }

    private static PotionEffectType bukkit(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        if (effect == null) {
            return null;
        }
        NamespacedKey key = effect.unwrapKey()
                .map(k -> NamespacedKey.fromString(k.identifier().toString()))
                .orElse(null);
        return key == null ? null : org.bukkit.Registry.EFFECT.get(key);
    }

    private static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> mojang(PotionEffectType effect) {
        return effect == null
                ? null
                : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                        .get(net.minecraft.resources.Identifier.parse(
                                effect.getKey().toString()))
                        .orElse(null);
    }
}
