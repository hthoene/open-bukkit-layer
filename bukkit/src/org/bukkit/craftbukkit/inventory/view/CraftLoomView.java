// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.block.banner.PatternType;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.LoomInventory;
import org.bukkit.inventory.view.LoomView;

/**
 * Compatibility name of the Bukkit view of one of Mojang's loom menus that a plugin runs (NMS
 * mode): plugins make the views of their own loom menus with it (InventoryFramework).
 */
public class CraftLoomView extends CraftInventoryView implements LoomView {
    public CraftLoomView(HumanEntity player, LoomInventory viewing, net.minecraft.world.inventory.LoomMenu container) {
        super(player, viewing, container);
    }

    private net.minecraft.world.inventory.LoomMenu loom() {
        return (net.minecraft.world.inventory.LoomMenu) getHandle();
    }

    @Override
    public LoomInventory getTopInventory() {
        return (LoomInventory) super.getTopInventory();
    }

    @Override
    public List<PatternType> getSelectablePatterns() {
        List<PatternType> out = new ArrayList<>();
        for (var pattern : loom().getSelectablePatterns()) {
            pattern.unwrapKey()
                    .map(k -> NamespacedKey.fromString(k.identifier().toString()))
                    .map(org.bukkit.Registry.BANNER_PATTERN::get)
                    .ifPresent(out::add);
        }
        return out;
    }

    @Override
    public int getSelectedPatternIndex() {
        return loom().getSelectedBannerPatternIndex();
    }
}
