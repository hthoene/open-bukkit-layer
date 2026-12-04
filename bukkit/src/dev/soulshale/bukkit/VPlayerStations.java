// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;

/**
 * {@code HumanEntity.openWorkbench} and the other workstation openers (#587): as on Paper, without
 * {@code force} the block at the location (the player's own without one) must be the workstation,
 * else nothing opens. The menu is the server's working menu of the workstation ({@link
 * VMenuTypes}), as a plugin's {@code MenuType} view.
 */
public interface VPlayerStations extends Player {
    private InventoryView openStation(String menu, Set<Material> blocks, Location location, boolean force) {
        Location at = location != null ? location : getLocation();
        if (!force && !blocks.contains(at.getBlock().getType())) {
            return null;
        }
        InventoryView view = new VMenuTypes.Builder(new VMenuTypes.Type(NamespacedKey.minecraft(menu))).location(at).checkReachable(!force).build(this);
        openInventory(view);
        return view;
    }

    @Override
    default InventoryView openWorkbench(Location location, boolean force) {
        return openStation("crafting", Set.of(Material.CRAFTING_TABLE), location, force);
    }

    @Override
    default InventoryView openAnvil(Location location, boolean force) {
        return openStation("anvil", Tag.ANVIL.getValues(), location, force);
    }

    @Override
    default InventoryView openCartographyTable(Location location, boolean force) {
        return openStation("cartography_table", Set.of(Material.CARTOGRAPHY_TABLE), location, force);
    }

    @Override
    default InventoryView openGrindstone(Location location, boolean force) {
        return openStation("grindstone", Set.of(Material.GRINDSTONE), location, force);
    }

    @Override
    default InventoryView openLoom(Location location, boolean force) {
        return openStation("loom", Set.of(Material.LOOM), location, force);
    }

    @Override
    default InventoryView openSmithingTable(Location location, boolean force) {
        return openStation("smithing", Set.of(Material.SMITHING_TABLE), location, force);
    }

    @Override
    default InventoryView openStonecutter(Location location, boolean force) {
        return openStation("stonecutter", Set.of(Material.STONECUTTER), location, force);
    }

    @Override
    default InventoryView openEnchanting(Location location, boolean force) {
        return openStation("enchantment", Set.of(Material.ENCHANTING_TABLE), location, force);
    }

    /**
     * A plugin's merchant ({@code Server.createMerchant}) trades with this player; null when it
     * trades with another one already, unless {@code force} closes that one's menu first.
     */
    @Override
    default InventoryView openMerchant(org.bukkit.inventory.Merchant merchant, boolean force) {
        VEntityKinds.notNull(merchant, "merchant");
        if (merchant.isTrading()) {
            if (!force) {
                return null;
            }
            merchant.getTrader().closeInventory();
        }
        InventoryView view = new VMenuTypes.Builder(new VMenuTypes.Type(NamespacedKey.minecraft("merchant"))).merchant(merchant).build(this);
        openInventory(view);
        return view;
    }
}
