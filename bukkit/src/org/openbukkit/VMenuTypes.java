// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.view.builder.InventoryViewBuilder;
import org.bukkit.inventory.view.builder.LocationInventoryViewBuilder;
import org.bukkit.inventory.view.builder.MerchantInventoryViewBuilder;

/**
 * The entries of Bukkit's menu type registry ({@code MenuType}): views a plugin builds and opens.
 * Storage menus ({@code generic_9x3}, {@code hopper}, ...) are a new plugin inventory; the
 * workstations that need no block ({@code anvil}, {@code crafting}, {@code grindstone}, ...) open
 * as the server's working menu. Menus that belong to a block entity or a merchant cannot be made
 * by a plugin.
 */
public final class VMenuTypes {
    private VMenuTypes() {}

    /** The registry entry of a key. */
    public static MenuType create(NamespacedKey key) {
        return new Type(key);
    }

    /** The inventory type and size of a storage menu; null for the other menus. */
    static Object[] storage(String path) {
        if (path.startsWith("generic_9x") && path.length() == 11 && Character.isDigit(path.charAt(10))) {
            return new Object[] {InventoryType.CHEST, 9 * (path.charAt(10) - '0')};
        }
        return switch (path) {
            case "generic_3x3" -> new Object[] {InventoryType.DISPENSER, 9};
            case "crafter_3x3" -> new Object[] {InventoryType.CRAFTER, 9};
            case "hopper" -> new Object[] {InventoryType.HOPPER, 5};
            case "shulker_box" -> new Object[] {InventoryType.SHULKER_BOX, 27};
            default -> null;
        };
    }

    /** The default title of a workstation a plugin may open; null for the other menus. */
    static String workstation(String path) {
        return switch (path) {
            case "anvil" -> "container.repair";
            case "crafting" -> "container.crafting";
            case "grindstone" -> "container.grindstone_title";
            case "stonecutter" -> "container.stonecutter";
            case "smithing" -> "container.upgrade";
            case "loom" -> "container.loom";
            case "cartography_table" -> "container.cartography_table";
            case "enchantment" -> "container.enchant";
            default -> null;
        };
    }

    /** The view interface of a menu type ({@code getInventoryViewClass}). */
    static Class<? extends InventoryView> viewInterface(String path) {
        return switch (path) {
            case "anvil" -> org.bukkit.inventory.view.AnvilView.class;
            case "beacon" -> org.bukkit.inventory.view.BeaconView.class;
            case "brewing_stand" -> org.bukkit.inventory.view.BrewingStandView.class;
            case "crafter_3x3" -> org.bukkit.inventory.view.CrafterView.class;
            case "enchantment" -> org.bukkit.inventory.view.EnchantmentView.class;
            case "furnace", "blast_furnace", "smoker" -> org.bukkit.inventory.view.FurnaceView.class;
            case "lectern" -> org.bukkit.inventory.view.LecternView.class;
            case "loom" -> org.bukkit.inventory.view.LoomView.class;
            case "merchant" -> org.bukkit.inventory.view.MerchantView.class;
            case "stonecutter" -> org.bukkit.inventory.view.StonecutterView.class;
            default -> InventoryView.class;
        };
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class Type implements MenuType.Typed {
        final NamespacedKey key;

        Type(NamespacedKey key) {
            this.key = key;
        }

        @Override
        public NamespacedKey getKey() {
            return key;
        }

        @Override
        public InventoryView create(HumanEntity player, Component title) {
            return builder().title(title).build(player);
        }

        @Override
        public InventoryView create(HumanEntity player, String title) {
            return create(player, title == null ? null : Texts.legacy(title));
        }

        @Override
        public MenuType.Typed typed() {
            return this;
        }

        @Override
        public MenuType.Typed typed(Class viewClass) {
            if (!viewClass.isAssignableFrom(getInventoryViewClass())) {
                throw new IllegalArgumentException("Cannot type " + key + " to " + viewClass.getName());
            }
            return this;
        }

        @Override
        public Class<? extends InventoryView> getInventoryViewClass() {
            return viewInterface(key.getKey());
        }

        @Override
        public InventoryViewBuilder builder() {
            return new Builder(this);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Type t && t.key.equals(key);
        }

        @Override
        public int hashCode() {
            return key.hashCode();
        }

        @Override
        public String toString() {
            return "MenuType{" + key + "}";
        }
    }

    /** Paper's view builders: a title, and for block and merchant menus where they belong. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class Builder implements LocationInventoryViewBuilder, MerchantInventoryViewBuilder {
        private final Type type;
        private Component title;
        private Location location;
        private Merchant merchant;
        private boolean checkReachable;

        Builder(Type type) {
            this.type = type;
        }

        @Override
        public Builder copy() {
            Builder b = new Builder(type);
            b.title = title;
            b.location = location == null ? null : location.clone();
            b.merchant = merchant;
            b.checkReachable = checkReachable;
            return b;
        }

        @Override
        public Builder title(Component title) {
            this.title = title;
            return this;
        }

        @Override
        public Builder checkReachable(boolean checkReachable) {
            this.checkReachable = checkReachable;
            return this;
        }

        @Override
        public Builder location(Location location) {
            this.location = location;
            return this;
        }

        @Override
        public Builder merchant(Merchant merchant) {
            this.merchant = merchant;
            return this;
        }

        @Override
        public InventoryView build(HumanEntity human) {
            if (!(human instanceof VPlayer player)) {
                throw new IllegalArgumentException("Menus open for players: " + human);
            }
            String path = type.key.getKey();
            if (location != null && location.getWorld() == player.getWorld() && merchant == null && checkReachable) {
                var state = location.getBlock().getState();
                if (state instanceof org.bukkit.inventory.InventoryHolder holder
                        && holder.getInventory() instanceof VInventory top
                        && type.key.toString().equals(player.liveMenu(top))) {
                    return VInventoryView.create(
                            player, top, title != null ? title : top.getType().defaultTitle());
                }
                if (path.equals("beacon") && state instanceof org.bukkit.block.Beacon) {
                    VMenuInventory inv = VMenuInventory.create(player, type.key.toString());
                    inv.bound = location.getBlock().getLocation();
                    return VInventoryView.create(
                            player, inv, title != null ? title : InventoryType.BEACON.defaultTitle());
                }
            }
            Object[] storage = storage(path);
            if (storage != null) {
                VCustomInventory inv =
                        VCustomInventory.create((InventoryType) storage[0], (int) storage[1], null, title);
                return VInventoryView.create(player, inv, inv.title);
            }
            if (path.equals("merchant")) {
                return VMerchant.view(player, merchant, title);
            }
            String defaultTitle = workstation(path);
            if (defaultTitle == null || merchant != null) {
                throw new UnsupportedOperationException("Open Bukkit Layer: plugin menus of type " + type.key);
            }
            // With a location whose reach is checked, the menu belongs to the block there (an anvil
            // wears, the enchanting table counts its bookshelves); else it works without a block.
            Component t = title != null ? title : Component.translatable(defaultTitle);
            VMenuInventory inv = VMenuInventory.create(player, type.key.toString());
            if (location != null && checkReachable) {
                inv.bound = location.getBlock().getLocation();
            }
            return VInventoryView.create(player, inv, t);
        }
    }

    /** Whether a view is a plugin workstation (opened through {@code open_menu} without a container). */
    static boolean pluginWorkstation(InventoryView view) {
        return view instanceof VInventoryView v
                && v.top instanceof VMenuInventory m
                && workstation(m.menuType.substring(m.menuType.indexOf(':') + 1)) != null;
    }
}
