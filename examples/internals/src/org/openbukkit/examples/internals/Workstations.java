// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.internals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftInventoryAnvil;
import org.bukkit.craftbukkit.inventory.CraftInventoryBeacon;
import org.bukkit.craftbukkit.inventory.CraftInventoryCartography;
import org.bukkit.craftbukkit.inventory.CraftInventoryEnchanting;
import org.bukkit.craftbukkit.inventory.CraftInventoryGrindstone;
import org.bukkit.craftbukkit.inventory.CraftInventoryLoom;
import org.bukkit.craftbukkit.inventory.CraftInventoryMerchant;
import org.bukkit.craftbukkit.inventory.CraftInventorySmithing;
import org.bukkit.craftbukkit.inventory.CraftInventoryStonecutter;
import org.bukkit.craftbukkit.inventory.view.CraftAnvilView;
import org.bukkit.craftbukkit.inventory.view.CraftBeaconView;
import org.bukkit.craftbukkit.inventory.view.CraftEnchantmentView;
import org.bukkit.craftbukkit.inventory.view.CraftLoomView;
import org.bukkit.craftbukkit.inventory.view.CraftMerchantView;
import org.bukkit.craftbukkit.inventory.view.CraftStonecutterView;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.BeaconInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.BeaconView;
import org.bukkit.potion.PotionEffectType;

/**
 * Workstation menus a plugin runs as InventoryFramework does: its container makes the menu
 * ({@code MenuProvider}), the menu's view is CraftBukkit's typed view over CraftBukkit's typed
 * inventory, and {@code HumanEntity.openInventory} of that inventory opens it ({@code workstation}; the
 * client takes the payment and closes it, {@code workstation_after}). {@code stations}: the other
 * workstation inventories and views, the legacy anvil costs, the prepare-result event and the open
 * event with a title of a listener's own.
 */
final class Workstations implements Listener {
    private final Logger log;
    private Inventory beacon;
    private SimpleContainer payment;
    private final List<String> events = new ArrayList<>();
    private boolean listening;

    Workstations(Logger log) {
        this.log = log;
    }

    /** A beacon whose payment slot is the plugin's container (InventoryFramework's beacon GUI). */
    private static final class PluginBeacon extends net.minecraft.world.inventory.BeaconMenu {
        private final net.minecraft.world.entity.player.Player who;
        private final Container input;
        private CraftBeaconView view;

        PluginBeacon(int id, net.minecraft.world.entity.player.Player who, Container input) {
            super(id, who.getInventory(), new SimpleContainerData(3), ContainerLevelAccess.NULL);
            this.who = who;
            this.input = input;
            Slot old = slots.get(0);
            Slot slot = new Slot(input, 0, old.x, old.y, Slot.Section.INPUT);
            slot.index = old.index;
            slots.set(0, slot);
        }

        public InventoryView getBukkitView() {
            if (view == null) {
                view = new CraftBeaconView(Bukkit.getPlayer(who.getUUID()), new CraftInventoryBeacon(input) {}, this);
            }
            return view;
        }
    }

    private static final class BeaconProvider extends SimpleContainer implements MenuProvider {
        BeaconProvider() {
            super(1);
        }

        @Override
        public AbstractContainerMenu createMenu(
                int id, net.minecraft.world.entity.player.Inventory own, net.minecraft.world.entity.player.Player who) {
            return new PluginBeacon(id, who, this);
        }

        @Override
        public net.minecraft.network.chat.Component getDisplayName() {
            return net.minecraft.network.chat.Component.literal("Beacon");
        }
    }

    /** An anvil whose view takes the costs set on its inventory (InventoryFramework's anvil GUI). */
    private static final class PluginAnvil extends net.minecraft.world.inventory.AnvilMenu {
        private final HumanEntity player;
        private final CraftInventoryAnvil inventory;
        private CraftAnvilView view;

        PluginAnvil(ServerPlayer who, HumanEntity player, CraftInventoryAnvil inventory) {
            super(99, who.getInventory());
            this.player = player;
            this.inventory = inventory;
        }

        public InventoryView getBukkitView() {
            if (view == null) {
                view = new CraftAnvilView(player, inventory, this);
                view.updateFromLegacy(inventory);
            }
            return view;
        }
    }

    @EventHandler
    public void open(InventoryOpenEvent e) {
        if (!listening) {
            return;
        }
        events.add("open " + e.getView().getType() + " own " + e.getInventory().equals(beacon));
        if (e.getInventory() instanceof AnvilInventory) {
            e.titleOverride(Component.text("Renamed"));
        }
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (beacon != null && e.getInventory().equals(beacon)) {
            events.add("click " + e.getRawSlot() + " " + e.getClick() + " current "
                    + (e.getCurrentItem() == null ? "none" : e.getCurrentItem().getType()));
        }
    }

    @EventHandler
    public void close(InventoryCloseEvent e) {
        if (beacon != null && e.getInventory().equals(beacon)) {
            events.add("close " + e.getView().getType());
        }
    }

    @EventHandler
    public void prepare(PrepareAnvilEvent e) {
        if (listening) {
            events.add("prepare " + e.getView().getRepairCost() + " " + stack(e.getResult()));
            e.setResult(new ItemStack(Material.NAME_TAG));
        }
    }

    /** Opens the plugin's beacon through Bukkit: its open event, its view and the payment the client sees. */
    void workstation(Player player) {
        events.clear();
        payment = new BeaconProvider();
        payment.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 2));
        beacon = new CraftInventoryBeacon(payment) {};
        listening = true;
        InventoryView view;
        try {
            view = player.openInventory(beacon);
        } finally {
            listening = false;
        }
        BeaconView typed = (BeaconView) view;
        typed.setPrimaryEffect(PotionEffectType.SPEED);
        log.info("workstation: " + view.getType() + ", open " + (player.getOpenInventory() == view) + ", top "
                + view.getTopInventory().equals(beacon) + " size "
                + view.getTopInventory().getSize() + " "
                + stack(((BeaconInventory) view.getTopInventory()).getItem()) + ", tier " + typed.getTier()
                + ", primary " + key(typed.getPrimaryEffect()) + ", secondary " + key(typed.getSecondaryEffect())
                + ", events " + events);
    }

    /** What the beacon, the player and the cursor hold after the client took the payment and closed it. */
    void after(Player player) {
        log.info("workstation after: payment " + payment.getItem(0) + ", player iron "
                + player.getInventory().all(Material.IRON_INGOT).values().stream()
                        .mapToInt(ItemStack::getAmount)
                        .sum()
                + ", cursor " + player.getItemOnCursor().getType() + ", open "
                + player.getOpenInventory().getType() + ", events " + events);
        beacon = null;
    }

    /** The other workstation inventories and views without opening them. */
    void stations(Player player, ServerPlayer who) {
        var smithing = new CraftInventorySmithing(null, new SimpleContainer(3), new ResultContainer()) {};
        smithing.setResult(new ItemStack(Material.NETHERITE_SWORD));
        smithing.setInputTemplate(new ItemStack(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
        log.info("stations smithing: " + smithing.getType() + " " + smithing.getSize() + " result "
                + smithing.getResult().getType() + " template "
                + smithing.getInputTemplate().getType() + " recipe "
                + smithing.getRecipe());
        var stonecutter = new CraftInventoryStonecutter(new SimpleContainer(1), new ResultContainer()) {};
        stonecutter.setInputItem(new ItemStack(Material.STONE));
        stonecutter.setResult(new ItemStack(Material.STONE_BRICKS));
        var grindstone = new CraftInventoryGrindstone(new SimpleContainer(2), new ResultContainer()) {};
        grindstone.setLowerItem(new ItemStack(Material.IRON_SWORD));
        var cartography = new CraftInventoryCartography(new SimpleContainer(2), new ResultContainer()) {};
        cartography.setResult(new ItemStack(Material.FILLED_MAP));
        var loom = new CraftInventoryLoom(new SimpleContainer(3), new ResultContainer()) {};
        log.info("stations inventories: " + stonecutter.getType() + " " + stonecutter.getSize() + " "
                + stonecutter.getInputItem().getType() + " -> "
                + stonecutter.getResult().getType() + ", "
                + grindstone.getType() + " " + grindstone.getSize() + " "
                + grindstone.getLowerItem().getType() + ", "
                + cartography.getType() + " " + cartography.getSize() + " "
                + cartography.getResult().getType() + ", "
                + loom.getType() + " " + loom.getSize());
        SimpleContainer shared = new SimpleContainer(1);
        log.info("stations equality: " + new CraftInventoryBeacon(shared).equals(new CraftInventoryBeacon(shared) {})
                + " " + new CraftInventoryBeacon(shared).equals(new CraftInventoryBeacon(new SimpleContainer(1))));

        var enchanting = new CraftInventoryEnchanting(new SimpleContainer(2)) {};
        enchanting.setItem(new ItemStack(Material.BOOK));
        enchanting.setSecondary(new ItemStack(Material.LAPIS_LAZULI, 3));
        var enchantView = new CraftEnchantmentView(
                player, enchanting, new net.minecraft.world.inventory.EnchantmentMenu(98, who.getInventory()));
        enchantView.setOffers(new EnchantmentOffer[] {new EnchantmentOffer(Enchantment.SHARPNESS, 2, 5), null, null});
        enchantView.setEnchantmentSeed(42);
        log.info("stations enchanting: " + enchanting.getType() + " "
                + enchanting.getItem().getType() + " "
                + enchanting.getSecondary().getAmount() + ", offers "
                + Arrays.stream(enchantView.getOffers())
                        .map(o -> o == null
                                ? "none"
                                : o.getEnchantment().getKey().getKey() + " " + o.getEnchantmentLevel() + " "
                                        + o.getCost())
                        .toList()
                + ", seed " + enchantView.getEnchantmentSeed());

        var stonecutterView = new CraftStonecutterView(
                player, stonecutter, new net.minecraft.world.inventory.StonecutterMenu(97, who.getInventory()));
        var loomView =
                new CraftLoomView(player, loom, new net.minecraft.world.inventory.LoomMenu(96, who.getInventory()));
        var merchant = new net.minecraft.world.entity.npc.ClientSideMerchant(who);
        var merchantMenu = new net.minecraft.world.inventory.MerchantMenu(95, who.getInventory(), merchant);
        // the menu's own trade container (Paper's constructor of it differs from Mojang's)
        var trades = (net.minecraft.world.inventory.MerchantContainer) merchantMenu.getSlot(0).container;
        var merchantInventory = new CraftInventoryMerchant(merchant, trades) {};
        var merchantView = new CraftMerchantView(player, merchantInventory, merchantMenu, merchant);
        log.info("stations views: stonecutter " + stonecutterView.getType() + " " + stonecutterView.getRecipeAmount()
                + " " + stonecutterView.getSelectedRecipeIndex() + " "
                + stonecutterView.getRecipes().size()
                + ", loom " + loomView.getType() + " "
                + loomView.getSelectablePatterns().size() + " "
                + loomView.getSelectedPatternIndex() + ", merchant "
                + merchantView.getTopInventory().getType() + " "
                + merchantInventory.getSize() + " " + merchantInventory.getSelectedRecipeIndex() + " "
                + merchantInventory.getSelectedRecipe());

        var anvil = new CraftInventoryAnvil(null, new SimpleContainer(2), new ResultContainer()) {};
        anvil.setRepairCost(7);
        anvil.setRepairCostAmount(2);
        var menu = new PluginAnvil(who, player, anvil);
        var anvilView = (CraftAnvilView) menu.getBukkitView();
        log.info("stations anvil: " + anvil.getType() + " " + anvil.getSize() + " cost " + anvil.getRepairCost()
                + ", view cost " + anvilView.getRepairCost() + " amount " + anvilView.getRepairItemCountCost()
                + " maximum " + anvilView.getMaximumRepairCost());
        events.clear();
        listening = true;
        try {
            CraftEventFactory.callPrepareResultEvent(menu, 2);
            var opened = CraftEventFactory.callInventoryOpenEventWithTitle(who, menu);
            log.info("stations events: result "
                    + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                            menu.getSlot(2).getItem().getItem())
                    + ", top result " + stack(anvil.getResult())
                    + ", title "
                    + (opened.getFirst() == null
                            ? "none"
                            : PlainTextComponentSerializer.plainText().serialize(opened.getFirst()))
                    + ", menu " + (opened.getSecond() == menu) + ", events " + events);
        } finally {
            listening = false;
        }
    }

    private static String stack(ItemStack item) {
        return item == null || item.isEmpty() ? "none" : item.getType() + "x" + item.getAmount();
    }

    private static String key(PotionEffectType type) {
        return type == null ? "none" : type.getKey().getKey();
    }
}
