// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.internals;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftContainer;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper's internals as plugins built against Paper's server call them, from the console ({@code
 * it <step>}): CraftBukkit's event factory for blocks a plugin places (Axiom), mobs it aims (LagFixer)
 * and entities it moves (TARDIS), with a listener that sees each event and cancels it on the second
 * call, and the menu type CraftContainer gives an inventory (menu title updates: CrazyCrates); Mojang's
 * damage sources of Bukkit's (VillagersRemember), map decoration types (ImageFrame), Paper's executor of the
 * server thread (FastAsyncWorldEdit), written books with pages as Mojang's texts (TPort) and the mend event
 * (eco) and trades as Mojang's offers and back (ProtocolLib). The
 * Mojang handles are looked up by name ({@code getHandle()}), the internals are linked directly. The
 * scenario test compares the reports of both servers.
 */
public final class InternalsPlugin extends JavaPlugin implements Listener {
    private boolean recording;
    private boolean cancel;
    private String seen = "none";

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void saw(Event e, String what) {
        if (recording) {
            seen = e.getEventName() + " " + what;
            if (cancel && e instanceof Cancellable c) {
                c.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void place(BlockPlaceEvent e) {
        saw(e, e.getPlayer().getName() + " at " + e.getBlockPlaced().getY());
    }

    @EventHandler
    public void target(EntityTargetLivingEntityEvent e) {
        saw(
                e,
                e.getEntity().getType() + " -> "
                        + (e.getTarget() == null ? "nobody" : e.getTarget().getName()));
    }

    @EventHandler
    public void teleport(EntityTeleportEvent e) {
        saw(
                e,
                e.getEntity().getType() + " to " + e.getTo().getBlockX() + ","
                        + e.getTo().getBlockZ());
    }

    @EventHandler
    public void mend(org.bukkit.event.player.PlayerItemMendEvent e) {
        saw(e, e.getPlayer().getName() + " " + e.getItem().getType() + " by " + e.getRepairAmount());
    }

    @EventHandler
    public void damaged(org.bukkit.event.entity.EntityDamageEvent e) {
        if (recording && e.getEntity() instanceof Zombie) {
            seen = e.getEventName() + " " + source(e.getDamageSource());
        }
    }

    /** Mojang's source of a Bukkit damage source, as plugins cast for it. */
    private static String source(org.bukkit.damage.DamageSource source) {
        var h = ((org.bukkit.craftbukkit.damage.CraftDamageSource) source).getHandle();
        return h.typeHolder().getRegisteredName() + " entity " + name(h.getEntity()) + " direct "
                + name(h.getDirectEntity()) + " at " + h.sourcePositionRaw();
    }

    private static String name(Entity e) {
        return e == null
                ? "none"
                : e.getType().builtInRegistryHolder().getRegisteredName() + " " + e.getScoreboardName();
    }

    private static Object handle(Object bukkit) throws ReflectiveOperationException {
        return bukkit.getClass().getMethod("getHandle").invoke(bukkit);
    }

    /** Runs {@code call} twice, the listener cancelling the second time, and reports both. */
    private void twice(String step, ThrowingSupplier<Event> call) throws ReflectiveOperationException {
        for (boolean c : new boolean[] {false, true}) {
            seen = "none";
            cancel = c;
            recording = true;
            Event e;
            try {
                e = call.get();
            } finally {
                recording = false;
            }
            getLogger()
                    .info(step + (c ? " cancelling" : "") + ": " + describe(e) + "; listener saw " + seen
                            + "; cancelled " + ((Cancellable) e).isCancelled());
        }
    }

    private static String describe(Event e) {
        return switch (e) {
            case org.bukkit.event.block.BlockMultiPlaceEvent m ->
                "multi " + m.getReplacedBlockStates().size()
                        + " blocks, against " + m.getBlockAgainst().getType() + ", item "
                        + m.getItemInHand().getType()
                        + ", hand " + m.getHand() + ", can build " + m.canBuild();
            case BlockPlaceEvent p ->
                "placed " + p.getBlockPlaced().getX() + "," + p.getBlockPlaced().getY() + ","
                        + p.getBlockPlaced().getZ() + " replacing "
                        + p.getBlockReplacedState().getType()
                        + ", against " + p.getBlockAgainst().getType() + ", item "
                        + p.getItemInHand().getType()
                        + ", hand " + p.getHand() + ", can build " + p.canBuild();
            case EntityTargetLivingEntityEvent t ->
                "target " + (t.getTarget() == null ? "nobody" : t.getTarget().getName()) + ", reason " + t.getReason();
            case EntityTeleportEvent t ->
                "from " + t.getFrom().getBlockX() + "," + t.getFrom().getBlockY() + ","
                        + t.getFrom().getBlockZ() + " to " + t.getTo().getX() + ","
                        + t.getTo().getY() + ","
                        + t.getTo().getZ();
            case org.bukkit.event.player.PlayerItemMendEvent m ->
                m.getItem().getType() + " damage "
                        + ((org.bukkit.inventory.meta.Damageable) m.getItem().getItemMeta()).getDamage()
                        + ", slot " + m.getSlot() + ", orb "
                        + m.getExperienceOrb().getExperience()
                        + ", repair " + m.getRepairAmount() + ", consumed " + m.getConsumedExperience();
            default -> e.getEventName();
        };
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws ReflectiveOperationException;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            Player player = Bukkit.getPlayerExact(args.length > 1 ? args[1] : "pt00000");
            World world = Bukkit.getWorlds().getFirst();
            ServerLevel level = (ServerLevel) handle(world);
            switch (args.length == 0 ? "" : args[0]) {
                case "place" -> {
                    BlockState before = world.getBlockAt(2, 200, -2).getState();
                    var who = (net.minecraft.world.entity.player.Player) handle(player);
                    twice(
                            "place",
                            () -> CraftEventFactory.callBlockPlaceEvent(
                                    level, who, InteractionHand.MAIN_HAND, before, new BlockPos(2, 199, -2)));
                }
                case "multiplace" -> {
                    List<BlockState> before = List.of(
                            world.getBlockAt(2, 200, -2).getState(),
                            world.getBlockAt(2, 201, -2).getState());
                    var who = (net.minecraft.world.entity.player.Player) handle(player);
                    twice(
                            "multiplace",
                            () -> CraftEventFactory.callBlockMultiPlaceEvent(
                                    level, who, InteractionHand.OFF_HAND, before, new BlockPos(2, 199, -2)));
                }
                case "mobs" -> mobs(world, player);
                case "menus" -> menus(player);
                case "damage" -> damage(world, player);
                case "mapcursors" -> mapCursors();
                case "executor" -> executor();
                case "book" -> book();
                case "mend" -> mend(world, player);
                case "merchant" -> merchant();
                default -> {
                    return false;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            getLogger().warning(String.join(" ", args) + " failed: " + e);
        }
        return true;
    }

    private void mobs(World world, Player player) throws ReflectiveOperationException {
        Zombie zombie = world.spawn(new Location(world, 6.5, 200, -2.5), Zombie.class, z -> {
            z.setAI(false);
            z.setSilent(true);
        });
        try {
            Entity mob = (Entity) handle(zombie);
            LivingEntity target = (LivingEntity) handle(player);
            twice(
                    "target",
                    () -> CraftEventFactory.callEntityTargetLivingEvent(
                            mob, target, EntityTargetEvent.TargetReason.CLOSEST_PLAYER));
            twice(
                    "untarget",
                    () -> CraftEventFactory.callEntityTargetLivingEvent(
                            mob, null, EntityTargetEvent.TargetReason.FORGOT_TARGET));
            twice("teleport", () -> CraftEventFactory.callEntityTeleportEvent(mob, 10.5, 201, -3.5));
        } finally {
            zombie.remove();
        }
    }

    private void menus(Player player) {
        List<Inventory> inventories = List.of(
                Bukkit.createInventory(null, 9),
                Bukkit.createInventory(null, 27),
                Bukkit.createInventory(null, 54),
                Bukkit.createInventory(null, InventoryType.HOPPER),
                Bukkit.createInventory(null, InventoryType.DISPENSER),
                Bukkit.createInventory(null, InventoryType.DROPPER),
                Bukkit.createInventory(null, InventoryType.ENDER_CHEST),
                Bukkit.createInventory(null, InventoryType.SHULKER_BOX),
                player.getInventory());
        StringBuilder out = new StringBuilder("menus:");
        for (Inventory inv : inventories) {
            out.append(' ')
                    .append(inv.getType())
                    .append('/')
                    .append(inv.getSize())
                    .append('=')
                    .append(BuiltInRegistries.MENU.getKey(CraftContainer.getNotchInventoryType(inv)));
        }
        getLogger().info(out.toString());
    }

    private void damage(World world, Player player) throws ReflectiveOperationException {
        var built = org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MAGIC)
                .withCausingEntity(player)
                .withDirectEntity(player)
                .build();
        getLogger().info("damage built: " + source(built));
        var at = org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.EXPLOSION)
                .withDamageLocation(new Location(world, 1.5, 70, -2.5))
                .build();
        getLogger().info("damage at: " + source(at));
        var craft = (org.bukkit.craftbukkit.damage.CraftDamageSource) built;
        var first = craft.getHandle();
        var second = craft.getHandle();
        getLogger().info("damage same handle: " + (first == second));
        Zombie zombie = world.spawn(new Location(world, 6.5, 200, -2.5), Zombie.class, z -> {
            z.setAI(false);
            z.setSilent(true);
        });
        try {
            seen = "none";
            recording = true;
            zombie.damage(2.0, player);
            recording = false;
            getLogger().info("damage event: " + seen);
        } finally {
            recording = false;
            zombie.remove();
        }
    }

    private void mapCursors() {
        StringBuilder out = new StringBuilder("map cursors:");
        for (var type : List.of(
                org.bukkit.map.MapCursor.Type.PLAYER,
                org.bukkit.map.MapCursor.Type.FRAME,
                org.bukkit.map.MapCursor.Type.RED_X,
                org.bukkit.map.MapCursor.Type.BANNER_WHITE,
                org.bukkit.map.MapCursor.Type.TARGET_POINT)) {
            var holder = org.bukkit.craftbukkit.map.CraftMapCursor.CraftType.bukkitToMinecraftHolder(type);
            out.append(' ')
                    .append(holder.getRegisteredName())
                    .append(holder.value().showOnItemFrame() ? "/frame" : "");
        }
        getLogger().info(out.toString());
    }

    /** Paper's executor of the server thread, called there and from another thread. */
    private void executor() {
        List<String> order = new java.util.ArrayList<>();
        io.papermc.paper.util.MCUtil.MAIN_EXECUTOR.execute(() -> order.add("task"));
        order.add("after");
        getLogger().info("executor on the server thread: " + order);
        Bukkit.getScheduler()
                .runTaskAsynchronously(
                        this,
                        () -> io.papermc.paper.util.MCUtil.MAIN_EXECUTOR.execute(() -> getLogger()
                                .info("executor from another thread: on the server thread "
                                        + Bukkit.isPrimaryThread())));
    }

    /** A written book as TPort makes it: title, author and pages as Mojang's texts through the meta's own method. */
    private void book() throws ReflectiveOperationException {
        var item = new org.bukkit.inventory.ItemStack(org.bukkit.Material.WRITTEN_BOOK);
        var meta = (org.bukkit.craftbukkit.inventory.CraftMetaBookSigned) item.getItemMeta();
        meta.setAuthor("Spaceman");
        boolean titled = meta.setTitle("TPort docs");
        var add = org.bukkit.craftbukkit.inventory.CraftMetaBookSigned.class.getDeclaredMethod(
                "internalAddPage", net.minecraft.network.chat.Component.class);
        add.setAccessible(true);
        add.invoke(
                meta,
                org.bukkit.craftbukkit.util.CraftChatMessage.fromJSON("{\"text\":\"page one\",\"color\":\"gold\"}"));
        add.invoke(
                meta,
                org.bukkit.craftbukkit.util.CraftChatMessage.fromJSON("[\"two \",{\"text\":\"bold\",\"bold\":true}]"));
        item.setItemMeta(meta);
        var after = (org.bukkit.inventory.meta.BookMeta) item.getItemMeta();
        getLogger()
                .info("book: titled " + titled + ", " + after.getTitle() + " by " + after.getAuthor() + ", "
                        + after.getPageCount() + " pages, signed meta "
                        + (after instanceof org.bukkit.craftbukkit.inventory.CraftMetaBookSigned)
                        + ", writable signed meta "
                        + (new org.bukkit.inventory.ItemStack(org.bukkit.Material.WRITABLE_BOOK).getItemMeta()
                                instanceof org.bukkit.craftbukkit.inventory.CraftMetaBookSigned));
        getLogger()
                .info("book content: "
                        + org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(item)
                                .get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT));
    }

    /** eco's mend event for an orb repairing the item in the player's hand. */
    private void mend(World world, Player player) throws ReflectiveOperationException {
        var tool = new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND_PICKAXE);
        tool.editMeta(org.bukkit.inventory.meta.Damageable.class, d -> d.setDamage(100));
        player.getInventory().setItemInMainHand(tool);
        var orb = world.spawn(
                new Location(world, 6.5, 200, -2.5), org.bukkit.entity.ExperienceOrb.class, o -> o.setExperience(7));
        try {
            var who = (net.minecraft.world.entity.player.Player) handle(player);
            var mojangOrb = (net.minecraft.world.entity.ExperienceOrb) handle(orb);
            var stack = who.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            twice(
                    "mend",
                    () -> CraftEventFactory.callPlayerItemMendEvent(
                            who, mojangOrb, stack, net.minecraft.world.entity.EquipmentSlot.MAINHAND, 6, 3));
        } finally {
            orb.remove();
            player.getInventory().setItemInMainHand(null);
        }
    }

    /** ProtocolLib's converter of trade lists: Bukkit's recipes to Mojang's offers and back. */
    private void merchant() throws ReflectiveOperationException {
        var named = new org.bukkit.inventory.ItemStack(org.bukkit.Material.BOOK, 2);
        named.editMeta(m -> m.displayName(net.kyori.adventure.text.Component.text("Ledger")));
        var recipe = new org.bukkit.inventory.MerchantRecipe(
                new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND, 3), 3, 12, false, 5, 0.2f, 4, -2, true);
        recipe.addIngredient(new org.bukkit.inventory.ItemStack(org.bukkit.Material.EMERALD, 7));
        recipe.addIngredient(named);
        var craft = org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(recipe);
        getLogger()
                .info("merchant same recipe: "
                        + (org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(craft) == craft));
        net.minecraft.world.item.trading.MerchantOffer offer = craft.toMinecraft();
        getLogger().info("merchant offer: " + offer(offer));
        getLogger().info("merchant back: " + recipe(asBukkit(offer)));
        var single = new org.bukkit.inventory.MerchantRecipe(
                new org.bukkit.inventory.ItemStack(org.bukkit.Material.APPLE), 1);
        single.addIngredient(new org.bukkit.inventory.ItemStack(org.bukkit.Material.EMERALD));
        getLogger()
                .info("merchant single: "
                        + offer(org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(single)
                                .toMinecraft()));
        var mojang = new net.minecraft.world.item.trading.MerchantOffer(
                new net.minecraft.world.item.trading.ItemCost(net.minecraft.world.item.Items.EMERALD, 5),
                java.util.Optional.empty(),
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE),
                1,
                10,
                2,
                0.05f);
        getLogger().info("merchant from mojang: " + recipe(asBukkit(mojang)));
        try {
            org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(new org.bukkit.inventory.MerchantRecipe(
                            new org.bukkit.inventory.ItemStack(org.bukkit.Material.APPLE), 1))
                    .toMinecraft();
            getLogger().info("merchant no ingredients: made");
        } catch (IllegalStateException e) {
            getLogger().info("merchant no ingredients: " + e.getMessage());
        }
    }

    private static org.bukkit.inventory.MerchantRecipe asBukkit(net.minecraft.world.item.trading.MerchantOffer offer)
            throws ReflectiveOperationException {
        return (org.bukkit.inventory.MerchantRecipe)
                offer.getClass().getMethod("asBukkit").invoke(offer);
    }

    private static String offer(net.minecraft.world.item.trading.MerchantOffer o) throws ReflectiveOperationException {
        return "a=" + cost(o.getItemCostA()) + " b=" + o.getItemCostB().map(InternalsPlugin::cost) + " result="
                + o.getResult() + " uses="
                + o.getUses() + "/" + o.getMaxUses() + " exp=" + o.shouldRewardExp() + " xp=" + o.getXp()
                + " multiplier=" + o.getPriceMultiplier() + " demand=" + o.getDemand() + " special="
                + o.getSpecialPriceDiff() + " ignoreDiscounts="
                + o.getClass().getField("ignoreDiscounts").getBoolean(o);
    }

    /** A trade's cost: its item and count, its name and whether it takes the plain item and the named one. */
    private static String cost(net.minecraft.world.item.trading.ItemCost c) {
        var named = new net.minecraft.world.item.ItemStack(c.item(), c.count());
        named.set(
                net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Ledger"));
        var name = c.itemStack().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        return c.item().getRegisteredName() + "x" + c.count() + (name == null ? "" : " '" + name.getString() + "'")
                + " plain=" + c.test(new net.minecraft.world.item.ItemStack(c.item(), c.count())) + " named="
                + c.test(named);
    }

    private static String recipe(org.bukkit.inventory.MerchantRecipe r) {
        return r.getClass().getSimpleName() + " ingredients="
                + r.getIngredients().stream().map(InternalsPlugin::stack).toList() + " result=" + stack(r.getResult())
                + " uses=" + r.getUses() + "/" + r.getMaxUses() + " exp=" + r.hasExperienceReward() + " xp="
                + r.getVillagerExperience() + " multiplier=" + r.getPriceMultiplier() + " demand=" + r.getDemand()
                + " special=" + r.getSpecialPrice() + " ignoreDiscounts=" + r.shouldIgnoreDiscounts();
    }

    private static String stack(org.bukkit.inventory.ItemStack s) {
        return s.getType() + "x" + s.getAmount()
                + (s.hasItemMeta() && s.getItemMeta().hasDisplayName()
                        ? " '"
                                + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                                        .serialize(s.getItemMeta().displayName())
                                + "'"
                        : "");
    }
}
