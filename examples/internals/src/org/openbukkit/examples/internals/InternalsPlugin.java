// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.internals;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.PlainMessageBodyImpl;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInputImpl;
import io.papermc.paper.registry.data.dialog.type.MultiActionType;
import io.papermc.paper.registry.data.dialog.type.MultiActionTypeImpl;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Nameable;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftContainer;
import org.bukkit.craftbukkit.inventory.CraftMetaBook;
import org.bukkit.craftbukkit.inventory.CraftMetaBookSigned;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.loot.LootTable;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper's internals as plugins built against Paper's server call them, from the console ({@code
 * it <step>}): CraftBukkit's event factory for blocks a plugin places (Axiom), mobs it aims (LagFixer)
 * and entities it moves (TARDIS), with a listener that sees each event and cancels it on the second
 * call, and the menu type CraftContainer gives an inventory (menu title updates: CrazyCrates). The
 * Mojang handles are looked up by name ({@code getHandle()}), the internals are linked directly. A
 * dialog built from Paper's Impl classes (NpcPlugin) whose custom click SimplePets' dialog library
 * answers (it reads PaperDialogResponseView's payload by reflection). TPort's written books (it casts
 * to CraftMetaBookSigned) and the CommandAPI's block state and loot table arguments, both driven
 * through the plugins' own classes. The scenario test compares the reports of both servers.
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
                case "dialog" -> dialog(player);
                case "book" -> book();
                case "capi" -> commandApi();
                default -> {
                    return false;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            getLogger().warning(String.join(" ", args) + " failed: " + e);
        }
        return true;
    }

    private void dialog(Player player) throws ReflectiveOperationException {
        var body = new PlainMessageBodyImpl(Component.text("Pet name"));
        TextDialogInput input = new TextDialogInputImpl.BuilderImpl("name", Component.text("Name"))
                .width(150)
                .build();
        ActionButton ok = ActionButton.builder(Component.text("OK"))
                .action(DialogAction.customClick(Key.key("scenario", "dialog"), null))
                .build();
        MultiActionType type =
                new MultiActionTypeImpl.BuilderImpl(List.of(ok)).columns(1).build();
        player.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Scenario"))
                        .body(List.of(body))
                        .inputs(List.of(input))
                        .build())
                .type(type)));
        getLogger()
                .info("dialog body " + body.width() + " input " + input.width() + "/" + input.maxLength() + " columns "
                        + type.columns());
        Plugin pets = Bukkit.getPluginManager().getPlugin("SimplePets");
        Class<?> uni = Class.forName(
                "simplepets.brainsynder.libs.bsdev.pluginutils.dialog.UniDialog",
                true,
                pets.getClass().getClassLoader());
        BiConsumer<UUID, Map<String, String>> answer = (who, values) -> {
            Player p = Bukkit.getPlayer(who);
            if (p != null) {
                p.sendMessage("dialog: " + new TreeMap<>(values));
            }
        };
        uni.getMethod("registerAction", String.class, String.class, BiConsumer.class)
                .invoke(null, "scenario", "dialog", answer);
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

    /** A plugin's class, loaded by that plugin. */
    private static Class<?> pluginClass(String plugin, String name) throws ClassNotFoundException {
        return Class.forName(
                name,
                true,
                Bukkit.getPluginManager().getPlugin(plugin).getClass().getClassLoader());
    }

    /**
     * TPort's written book: its Book casts the meta to CraftMetaBookSigned, sets title and author
     * there and adds each page as Mojang's text through Paper's private internalAddPage.
     */
    private void book() throws ReflectiveOperationException {
        Class<?> bookClass = pluginClass("TPort", "com.spaceman.tport.fancyMessage.book.Book");
        Object book = bookClass.getConstructor(String.class, String.class).newInstance("Scenario", "Tester");
        Object page = bookClass.getMethod("createPage").invoke(book);
        page.getClass().getMethod("addText", String.class).invoke(page, "First page");
        page = bookClass.getMethod("createPage").invoke(book);
        page.getClass().getMethod("addText", String.class).invoke(page, "Second page");
        ItemStack written =
                (ItemStack) bookClass.getMethod("getWrittenBook", Player.class).invoke(book, (Player) null);
        BookMeta meta = (BookMeta) written.getItemMeta();
        StringBuilder out = new StringBuilder("book ")
                .append(written.getType())
                .append(" signed meta ")
                .append(meta instanceof CraftMetaBookSigned)
                .append(", writable meta ")
                .append(new ItemStack(Material.WRITABLE_BOOK).getItemMeta() instanceof CraftMetaBook)
                .append(", title ")
                .append(meta.getTitle())
                .append(", author ")
                .append(meta.getAuthor())
                .append(", pages");
        for (Component c : meta.pages()) {
            out.append(" '")
                    .append(PlainTextComponentSerializer.plainText().serialize(c))
                    .append('\'');
        }
        getLogger().info(out.toString());
    }

    /**
     * The CommandAPI's block state and loot table arguments (its NMS code makes the state with
     * CraftBlockStates.getBlockState, loads the data with CraftBlockEntityState.loadData and
     * looks the table up with CraftLootTable.minecraftToBukkit): registers /itcapi once, which
     * reports what it got.
     */
    private void commandApi() throws ReflectiveOperationException {
        Class<?> command = pluginClass("CommandAPI", "dev.jorel.commandapi.CommandAPICommand");
        Class<?> executor = pluginClass("CommandAPI", "dev.jorel.commandapi.executors.CommandExecutor");
        Class<?> arguments = pluginClass("CommandAPI", "dev.jorel.commandapi.executors.CommandArguments");
        Class<?> types = pluginClass("CommandAPI", "dev.jorel.commandapi.executors.ExecutorType");
        Object block = pluginClass("CommandAPI", "dev.jorel.commandapi.arguments.BlockStateArgument")
                .getConstructor(String.class)
                .newInstance("block");
        Object loot = pluginClass("CommandAPI", "dev.jorel.commandapi.arguments.LootTableArgument")
                .getConstructor(String.class)
                .newInstance("loot");
        java.lang.reflect.Method get = arguments.getMethod("get", String.class);
        Object run = java.lang.reflect.Proxy.newProxyInstance(
                executor.getClassLoader(), new Class<?>[] {executor}, (proxy, method, args) -> {
                    if (method.isDefault()) {
                        return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    if (method.getName().equals("run") && args.length == 2) {
                        report((BlockState) get.invoke(args[1], "block"), (LootTable) get.invoke(args[1], "loot"));
                        return null;
                    }
                    return switch (method.getName()) {
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> "itcapi executor";
                    };
                });
        Object cmd = command.getConstructor(String.class).newInstance("itcapi");
        cmd = command.getMethod("withArguments", List.class).invoke(cmd, List.of(block, loot));
        cmd = command.getMethod("executes", executor, types.arrayType())
                .invoke(cmd, run, java.lang.reflect.Array.newInstance(types, 0));
        command.getMethod("register", JavaPlugin.class).invoke(cmd, this);
        getLogger().info("capi registered");
    }

    private void report(BlockState state, LootTable table) {
        getLogger()
                .info("capi block " + state.getBlockData().getAsString() + " at " + state.getX() + ","
                        + state.getY() + "," + state.getZ() + ", placed " + state.isPlaced() + ", tile "
                        + (state instanceof TileState) + ", name "
                        + (state instanceof Nameable n && n.customName() != null
                                ? PlainTextComponentSerializer.plainText().serialize(n.customName())
                                : "none")
                        + "; loot " + (table == null ? "none" : table.getKey()));
    }
}
