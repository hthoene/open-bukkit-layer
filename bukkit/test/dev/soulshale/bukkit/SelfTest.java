// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.io.File;
import java.io.InputStream;
import java.util.UUID;
import java.util.jar.JarFile;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginDescriptionFile;

/** Checks the layer without a server: every implementation class is generated and usable. */
public final class SelfTest {
    private SelfTest() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok: " + what);
    }

    /** Plugin scoreboards (#529): objectives, scores, display slots, teams; text as network NBT. */
    private static void scoreboards() {
        check(org.bukkit.scoreboard.Criteria.DUMMY.getName().equals("dummy")
                && org.bukkit.scoreboard.Criteria.HEALTH.isReadOnly()
                && org.bukkit.scoreboard.Criteria.HEALTH.getDefaultRenderType() == org.bukkit.scoreboard.RenderType.HEARTS
                && org.bukkit.scoreboard.Criteria.create("dummy") == org.bukkit.scoreboard.Criteria.DUMMY,
                "scoreboard criteria");
        org.bukkit.scoreboard.Scoreboard board = Layer.server.getScoreboardManager().getNewScoreboard();
        check(board != Layer.server.getScoreboardManager().getMainScoreboard()
                && board != Layer.server.getScoreboardManager().getNewScoreboard(), "new scoreboards are their own");
        var side = board.registerNewObjective("side", org.bukkit.scoreboard.Criteria.DUMMY,
                net.kyori.adventure.text.Component.text("Title"));
        try {
            board.registerNewObjective("side", "dummy", "again");
            check(false, "duplicate objective is rejected");
        } catch (IllegalArgumentException e) {
            check(true, "duplicate objective is rejected");
        }
        side.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
        side.getScore("line").setScore(7);
        side.getScore("other").customName(net.kyori.adventure.text.Component.text("x"));
        check(board.getObjective(org.bukkit.scoreboard.DisplaySlot.SIDEBAR) == side
                && side.getDisplaySlot() == org.bukkit.scoreboard.DisplaySlot.SIDEBAR
                && side.getScore("line").getScore() == 7 && side.getScore("line").isScoreSet()
                && !side.getScore("none").isScoreSet() && side.getScore("other").getScore() == 0
                && board.getEntries().equals(java.util.Set.of("line", "other"))
                && board.getScores("line").size() == 1 && board.getObjectivesByCriteria("dummy").contains(side),
                "objective scores and display slot");
        side.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME);
        board.resetScores("line");
        check(board.getObjective(org.bukkit.scoreboard.DisplaySlot.SIDEBAR) == null
                && board.getObjective(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME) == side
                && !side.getScore("line").isScoreSet(), "display slot moves, scores reset");
        side.unregister();
        try {
            side.getName();
            check(false, "unregistered objective throws");
        } catch (IllegalStateException e) {
            check(board.getObjectives().isEmpty() && board.getObjective(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME) == null,
                    "unregistered objective throws and leaves its slot");
        }
        var red = board.registerNewTeam("red");
        var blue = board.registerNewTeam("blue");
        red.addEntry("Alex");
        blue.addEntry("Alex");
        red.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY, org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);
        red.setColor(org.bukkit.ChatColor.RED);
        check(board.getEntryTeam("Alex") == blue && !red.hasEntry("Alex") && blue.getSize() == 1
                && red.getColor() == org.bukkit.ChatColor.RED
                && red.getNameTagVisibility() == org.bukkit.scoreboard.NameTagVisibility.HIDE_FOR_OWN_TEAM,
                "team entries move between teams, options");
        check(blue.removeEntry("Alex") && !blue.removeEntry("Alex") && board.getEntryTeam("Alex") == null, "team entry removal");
        ClientPackets.Buf b = new ClientPackets.Buf().component(net.kyori.adventure.text.Component.text("a"));
        check(java.util.Arrays.equals(b.out.toByteArray(), new byte[] {8, 0, 1, 'a'}), "plain text as an NBT string");
        b = new ClientPackets.Buf().component(net.kyori.adventure.text.Component.text("a",
                net.kyori.adventure.text.format.NamedTextColor.RED).append(net.kyori.adventure.text.Component.text("b")));
        byte[] nbt = b.out.toByteArray();
        check(nbt[0] == 10 && nbt[nbt.length - 1] == 0 && new String(nbt, java.nio.charset.StandardCharsets.UTF_8).contains("red"),
                "styled text as an NBT compound");
    }

    /** Block states of block entities (#529): the kind by block entity type, its data as the snapshot. */
    private static void blockStates() throws Throwable {
        VWorld world = (VWorld) VWorld.NEW.invokeExact(0, "minecraft:overworld");
        java.util.function.Function<String, java.util.Map<String, Object>> nbt = s -> Snbt.compound(s);
        var sign = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply(
                "{id:\"minecraft:sign\",front_text:{messages:[\"a\",{text:\"b\"},\"\",\"\"],color:\"red\",has_glowing_text:1b},is_waxed:0b}"));
        check(sign instanceof org.bukkit.block.Sign s && !(sign instanceof org.bukkit.block.HangingSign)
                && s.getSide(org.bukkit.block.sign.Side.FRONT).getLine(1).equals("b")
                && s.getSide(org.bukkit.block.sign.Side.FRONT).isGlowingText()
                && s.getSide(org.bukkit.block.sign.Side.FRONT).getColor() == org.bukkit.DyeColor.RED
                && s.getSide(org.bukkit.block.sign.Side.BACK).getLine(0).isEmpty() && !s.isWaxed(), "sign state reads both sides");
        var front = ((org.bukkit.block.Sign) sign).getSide(org.bukkit.block.sign.Side.FRONT);
        front.line(3, net.kyori.adventure.text.Component.text("d"));
        check(front.getLine(3).equals("d") && front.getLine(0).equals("a"), "sign line change keeps the other lines");
        check(VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:hanging_sign\"}")) instanceof org.bukkit.block.HangingSign,
                "hanging sign state");
        var spawner = (org.bukkit.block.CreatureSpawner) VTileKinds.of(world, 0, 64, 0, 1, nbt.apply(
                "{id:\"minecraft:mob_spawner\",Delay:20s,MinSpawnDelay:200s,MaxSpawnDelay:800s,SpawnCount:4s}"));
        spawner.setMaxSpawnDelay(400);
        spawner.setSpawnCount(2);
        check(spawner.getMaxSpawnDelay() == 400 && spawner.getSpawnCount() == 2 && spawner.getMinSpawnDelay() == 200,
                "spawner timing");
        try {
            spawner.setMinSpawnDelay(500);
            check(false, "spawner rejects a minimum above the maximum");
        } catch (IllegalArgumentException e) {
            check(true, "spawner rejects a minimum above the maximum");
        }
        var chest = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:chest\",Items:[]}"));
        var barrel = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:barrel\",Items:[]}"));
        var furnace = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:blast_furnace\",cooking_total_time:100s}"));
        check(chest instanceof org.bukkit.block.Chest && barrel instanceof org.bukkit.block.Barrel
                && furnace instanceof org.bukkit.block.BlastFurnace f && f.getCookTimeTotal() == 100,
                "container states");
        // The inventories' types need the server's registries (InventoryType names menu types): their
        // classes are generated here, with each kind's slots.
        check(org.bukkit.inventory.FurnaceInventory.class.isAssignableFrom(Impl.of(VBlockInventory.class, InventorySlots.Furnace.class))
                && org.bukkit.inventory.BrewerInventory.class.isAssignableFrom(Impl.of(VBlockInventory.class, InventorySlots.Brewer.class))
                && org.bukkit.inventory.DoubleChestInventory.class.isAssignableFrom(Impl.of(VContainerState.VDoubleChest.class))
                && org.bukkit.inventory.CraftingInventory.class.isAssignableFrom(Impl.of(VMenuInventory.class, InventorySlots.Crafting.class)),
                "block and menu inventory classes");
        var hopper = (org.bukkit.block.Hopper) VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:hopper\",TransferCooldown:3}"));
        hopper.setLock("key");
        check(hopper.getTransferCooldown() == 3 && hopper.isLocked() && hopper.getLock().equals("key"), "hopper cooldown and lock");
        var structure = (org.bukkit.block.Structure) VTileKinds.of(world, 0, 64, 0, 1, nbt.apply(
                "{id:\"minecraft:structure_block\",name:\"a:b\",sizeX:3,sizeY:4,sizeZ:5,mode:\"SAVE\",integrity:0.5f}"));
        check(structure.getStructureName().equals("a:b") && structure.getStructureSize().getBlockY() == 4
                && structure.getUsageMode() == org.bukkit.block.structure.UsageMode.SAVE && structure.getIntegrity() == 0.5f,
                "structure block state");
        var campfire = (org.bukkit.block.Campfire) VTileKinds.of(world, 0, 64, 0, 1, nbt.apply(
                "{id:\"minecraft:campfire\",CookingTimes:[I;1,2,3,4],CookingTotalTimes:[I;5,6,7,8]}"));
        campfire.setCookTime(0, 9);
        check(campfire.getCookTime(0) == 9 && campfire.getCookTime(3) == 4 && campfire.getCookTimeTotal(1) == 6, "campfire cooking times");
        var command = (org.bukkit.block.CommandBlock) VTileKinds.of(world, 0, 64, 0, 1, nbt.apply(
                "{id:\"minecraft:command_block\",Command:\"say hi\",SuccessCount:2}"));
        check(command.getCommand().equals("say hi") && command.getName().equals("@") && command.getSuccessCount() == 2,
                "command block state");
        check(VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:ender_chest\"}")) instanceof org.bukkit.block.EnderChest
                && !(VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:unknown\"}")) instanceof org.bukkit.block.Container),
                "other block entities");
    }

    /** Item metas of the kinds over item components (#529). */
    private static void itemMetas() {
        var book = (org.bukkit.inventory.meta.BookMeta) VItemMeta.create(org.bukkit.Material.WRITTEN_BOOK);
        book.setTitle("Story");
        book.setAuthor("Alex");
        book.addPages(net.kyori.adventure.text.Component.text("one"), net.kyori.adventure.text.Component.text("two"));
        book.setGeneration(org.bukkit.inventory.meta.BookMeta.Generation.COPY_OF_COPY);
        var copy = book.clone();
        check(copy.getTitle().equals("Story") && copy.getAuthor().equals("Alex") && copy.getPageCount() == 2
                && copy.getPage(2).equals("two") && copy.getGeneration() == org.bukkit.inventory.meta.BookMeta.Generation.COPY_OF_COPY
                && copy.equals(book), "written book meta");
        var writable = (org.bukkit.inventory.meta.WritableBookMeta) VItemMeta.create(org.bukkit.Material.WRITABLE_BOOK);
        writable.addPage("draft");
        check(writable.getPages().equals(java.util.List.of("draft")) && !((org.bukkit.inventory.meta.BookMeta) writable).hasTitle(),
                "writable book meta");
        var bottle = (org.bukkit.inventory.meta.OminousBottleMeta) VItemMeta.create(org.bukkit.Material.OMINOUS_BOTTLE);
        bottle.setAmplifier(3);
        var stand = (com.destroystokyo.paper.inventory.meta.ArmorStandMeta) VItemMeta.create(org.bukkit.Material.ARMOR_STAND);
        stand.setSmall(true);
        var map = (org.bukkit.inventory.meta.MapMeta) VItemMeta.create(org.bukkit.Material.FILLED_MAP);
        map.setMapId(7);
        map.setScaling(true);
        var recipes = (org.bukkit.inventory.meta.KnowledgeBookMeta) VItemMeta.create(org.bukkit.Material.KNOWLEDGE_BOOK);
        recipes.addRecipe(org.bukkit.NamespacedKey.minecraft("stick"));
        var axolotl = (org.bukkit.inventory.meta.AxolotlBucketMeta) VItemMeta.create(org.bukkit.Material.AXOLOTL_BUCKET);
        axolotl.setVariant(org.bukkit.entity.Axolotl.Variant.BLUE);
        check(bottle.getAmplifier() == 3 && stand.isSmall() && !stand.isMarker() && map.getMapId() == 7 && map.isScaling()
                && recipes.getRecipes().equals(java.util.List.of(org.bukkit.NamespacedKey.minecraft("stick")))
                && axolotl.getVariant() == org.bukkit.entity.Axolotl.Variant.BLUE
                && VItemMeta.create(org.bukkit.Material.SHIELD) instanceof org.bukkit.inventory.meta.ShieldMeta
                && VItemMeta.create(org.bukkit.Material.SHIELD) instanceof org.bukkit.inventory.meta.BlockStateMeta
                && !(VItemMeta.create(org.bukkit.Material.WHITE_BANNER) instanceof org.bukkit.inventory.meta.ShieldMeta),
                "item meta kinds over their components");
    }

    /** Paper's data component values over Vanilla's components (#529): built, written and read back. */
    private static void dataComponents() {
        Impl.of(io.papermc.paper.datacomponent.item.SoulshaleItemComponents.class);
        var food = io.papermc.paper.datacomponent.item.FoodProperties.food().nutrition(4).saturation(2.5f).canAlwaysEat(true).build();
        check(VMoreComponents.read(io.papermc.paper.datacomponent.item.FoodProperties.class, VMoreComponents.write(food)).equals(food)
                && food.toBuilder().nutrition(6).build().nutrition() == 6, "food component");
        var book = io.papermc.paper.datacomponent.item.WrittenBookContent.writtenBookContent("Title", "Alex")
                .addPage(net.kyori.adventure.text.Component.text("page")).generation(1).build();
        var back = (io.papermc.paper.datacomponent.item.WrittenBookContent) VMoreComponents.read(
                io.papermc.paper.datacomponent.item.WrittenBookContent.class, VMoreComponents.write(book));
        check(back.title().raw().equals("Title") && back.author().equals("Alex") && back.generation() == 1
                && back.pages().getFirst().raw().equals(net.kyori.adventure.text.Component.text("page")), "written book component");
        var equip = io.papermc.paper.datacomponent.item.Equippable.equippable(org.bukkit.inventory.EquipmentSlot.HEAD)
                .assetId(net.kyori.adventure.key.Key.key("test:hat")).build();
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> nbt = (java.util.Map<String, Object>) VMoreComponents.write(equip);
        check(nbt.get("slot").equals("head") && nbt.get("asset_id").equals("test:hat") && Boolean.TRUE.equals(nbt.get("swappable"))
                && VMoreComponents.read(io.papermc.paper.datacomponent.item.Equippable.class, nbt).equals(equip), "equippable component");
        var weapon = io.papermc.paper.datacomponent.item.Weapon.weapon().itemDamagePerAttack(2).build();
        var cooldown = io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(1.5f).build();
        check(VMoreComponents.read(io.papermc.paper.datacomponent.item.Weapon.class, VMoreComponents.write(weapon)).equals(weapon)
                && VMoreComponents.read(io.papermc.paper.datacomponent.item.UseCooldown.class, VMoreComponents.write(cooldown)).equals(cooldown),
                "weapon and cooldown components");
    }

    public static void main(String[] args) throws Throwable {
        String packaged = java.nio.file.Files.readAllLines(new File(args[0], "bukkit/plugin.toml").toPath()).stream()
                .filter(l -> l.startsWith("version = ")).findFirst().orElseThrow().replace("version = ", "").replace("\"", "");
        check(new VBuildInfo().asString(io.papermc.paper.ServerBuildInfo.StringRepresentation.VERSION_FULL)
                .equals("Soulshale 26.3 (Bukkit layer " + packaged + ")"), "version string names the layer version " + packaged);
        for (Class<?> c : new Class<?>[] {VServer.class, VWorld.class, VBlock.class, VEntity.class, VPlayer.class,
                VConsole.class, VPluginManager.class, VScheduler.class, VBridge.class, VOfflinePlayer.class, VProfile.class,
                VChunk.class, VWorldBorder.class, VUnsafe.class, VScoreboard.class, VScoreboard.VTeam.class,
                VPlayerInventory.class, dev.soulshale.bukkit.registry.VBlockType.class,
                dev.soulshale.bukkit.registry.VItemType.class, org.bukkit.craftbukkit.CraftServerBase.class}) {
            Class<?> impl = Impl.of(c);
            check(c.isAssignableFrom(impl) && !java.lang.reflect.Modifier.isAbstract(impl.getModifiers()),
                    "generated " + impl.getName());
        }
        Layer.server = Impl.create(org.bukkit.craftbukkit.CraftServerBase.class);
        org.bukkit.Bukkit.setServer(Layer.server);
        Layer.server.init(new File("."));
        Class<?> serverClass = Layer.server.getClass();
        check(serverClass.getName().equals("org.bukkit.craftbukkit.CraftServer")
                && serverClass.getDeclaredField("commandMap").get(Layer.server) == Layer.server.getCommandMap()
                && serverClass.getDeclaredMethod("getCommandMap") != null
                && serverClass.getDeclaredMethod("getMinecraftVersion") != null,
                "server class as on Paper (name, commandMap field, declared getCommandMap/getMinecraftVersion)");
        check(Layer.server.getPluginManager() instanceof org.bukkit.plugin.SimplePluginManager, "plugin manager is a SimplePluginManager");
        World world = (VWorld) VWorld.NEW.invokeExact(0, "minecraft:overworld");
        check(world.getName().equals("world") && world.getEnvironment() == World.Environment.NORMAL, "world name");
        Block block = world.getBlockAt(1, 2, 3);
        check(block.getRelative(org.bukkit.block.BlockFace.UP).getY() == 3, "block relative");
        Player player = VPlayer.create((VWorld) world, UUID.randomUUID(), "Alex");
        check(player.getName().equals("Alex"), "player name");
        try {
            player.getAttackCooldown();
            check(false, "unimplemented method throws");
        } catch (UnsupportedOperationException e) {
            check(e.getMessage().contains("getAttackCooldown") && e.getMessage().contains("not implemented"),
                    "unimplemented method throws: " + e.getMessage());
        }
        // Item stacks without Mojang's classes (#383): linking the item classes (verifying their code, as
        // new ItemStack(type) does through VItemType) and loading CraftItemStack by name resolve no
        // Mojang type. Making a stack needs the server's registries, which this test has not.
        for (String name : new String[] {"dev.soulshale.bukkit.VItemStack", "dev.soulshale.bukkit.VItemMeta",
                "dev.soulshale.bukkit.registry.VItemType", "org.bukkit.craftbukkit.inventory.CraftItemStack"}) {
            check(Class.forName(name).getSimpleName() != null, "item class links without Mojang's classes: " + name);
        }
        // LuckPerms reflects over CraftEntity's own members without NMS mode and replaces the
        // shared permissions of entities that are not players.
        java.lang.reflect.Method permBase = org.bukkit.craftbukkit.entity.CraftEntity.class.getDeclaredMethod("getPermissibleBase");
        permBase.setAccessible(true);
        java.lang.reflect.Field permField = org.bukkit.craftbukkit.entity.CraftEntity.class.getDeclaredField("perm");
        permField.setAccessible(true);
        check(permBase.invoke(null) == permField.get(null), "CraftEntity.getPermissibleBase and perm without Mojang's classes");
        // Multiverse-Inventories and others reflect over the entity classes' own members (#521).
        for (Class<?> c : new Class<?>[] {org.bukkit.craftbukkit.entity.CraftEntity.class,
                org.bukkit.craftbukkit.entity.CraftLivingEntity.class, org.bukkit.craftbukkit.entity.CraftHumanEntity.class,
                org.bukkit.craftbukkit.entity.CraftPlayer.class}) {
            check(c.getDeclaredMethods() != null && c.getDeclaredFields() != null,
                    c.getSimpleName() + " members reflect without Mojang's classes");
        }
        // In NMS mode the CraftBukkit entity classes declare getHandle (ViaVersion's getDeclaredMethod).
        for (String name : new String[] {"org.bukkit.craftbukkit.entity.CraftEntity", "org.bukkit.craftbukkit.entity.CraftPlayer"}) {
            byte[] plain;
            try (InputStream in = SelfTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
                plain = in.readAllBytes();
            }
            check(java.lang.classfile.ClassFile.of().parse(dev.soulshale.bukkit.boot.LayerLoader.declareHandle(name, plain))
                    .methods().stream().anyMatch(m -> m.methodName().equalsString("getHandle"))
                    && java.lang.classfile.ClassFile.of().parse(plain).methods().stream()
                    .noneMatch(m -> m.methodName().equalsString("getHandle")), name + " declares getHandle in NMS mode only");
        }
        apiGaps(world);
        // WorldEdit's and FAWE's click debouncer reads the tick in every PlayerInteractEvent: unimplemented,
        // it threw before the wand cancelled the left click, and the block broke.
        check(!java.lang.reflect.Modifier.isAbstract(VServer.class.getDeclaredMethod("getCurrentTick").getModifiers()),
                "Server.getCurrentTick is implemented");
        check(Layer.server.getPluginCommand("none") == null, "no commands");
        scoreboards();
        blockStates();
        itemMetas();
        dataComponents();
        org.bukkit.permissions.Permission node = new org.bukkit.permissions.Permission("test.node",
                org.bukkit.permissions.PermissionDefault.TRUE);
        Layer.server.getPluginManager().addPermission(node);
        check(Layer.server.getPluginManager().getPermission("TEST.node") == node
                && Layer.server.getPluginManager().getDefaultPermissions(false).contains(node), "permission registry");
        if (args.length > 0) {
            for (String name : new String[] {"HelloBukkit.jar", "VBench.jar"}) {
                try (JarFile jar = new JarFile(new File(args[0], name)); InputStream in = jar.getInputStream(jar.getJarEntry("plugin.yml"))) {
                    PluginDescriptionFile d = new PluginDescriptionFile(in);
                    check(!d.getCommands().isEmpty(), "plugin.yml of " + d.getFullName());
                }
            }
        }
        System.out.println("self test passed");
    }

    /** The API gaps the plugin test found (#521) that need no server. */
    private static void apiGaps(World world) throws Exception {
        // Brigadier argument types: selectors and positions are read with Vanilla's rules. The
        // service class is generated before its first use, as Layer.load does.
        Impl.of(io.papermc.paper.command.brigadier.argument.SoulshaleArguments.class);
        var args = io.papermc.paper.command.brigadier.argument.ArgumentTypes.class;
        check(io.papermc.paper.command.brigadier.argument.ArgumentTypes.players()
                .parse(new com.mojang.brigadier.StringReader("@a[limit=2,distance=..5]")) != null, "players selector with options");
        check(throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.player()
                .parse(new com.mojang.brigadier.StringReader("@a"))), "player argument refuses @a");
        check(throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.players()
                .parse(new com.mojang.brigadier.StringReader("@e"))), "players argument refuses @e");
        check(throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.blockPosition()
                .parse(new com.mojang.brigadier.StringReader("~ ~1 ^"))), "block position refuses mixed ~ and ^");
        check(io.papermc.paper.command.brigadier.argument.ArgumentTypes.integerRange()
                .parse(new com.mojang.brigadier.StringReader("1..5")).range().upperEndpoint() == 5, "integer range " + args.getSimpleName());
        // Old enum names (LevelledMobs' EntityType.valueOf("ENDER_CRYSTAL")).
        check(LegacyNames.entityType("ENDER_CRYSTAL") == org.bukkit.entity.EntityType.END_CRYSTAL
                && "END_CRYSTAL".equals(org.bukkit.Bukkit.getUnsafe().get(org.bukkit.entity.EntityType.class, "ENDER_CRYSTAL")),
                "old EntityType names");
        // Recipes plugins add are kept (LifeStealZ, InteractionVisualizer remove theirs first).
        org.bukkit.NamespacedKey key = new org.bukkit.NamespacedKey("selftest", "recipe");
        TestRecipe recipe = new TestRecipe(key);
        check(!Layer.server.removeRecipe(key) && Layer.server.addRecipe(recipe) && Layer.server.getRecipe(key) == recipe
                && Layer.server.removeRecipe(key) && !Layer.server.hasRecipe(key), "recipe registry");
        boolean console = false;
        for (net.kyori.adventure.audience.Audience a : Layer.server.audiences()) {
            console |= a == Layer.server.getConsoleSender();
        }
        check(console, "server audiences include the console");
        // Worlds builds its argument types' messages through Paper's MessageComponentSerializer.
        net.kyori.adventure.text.Component text = net.kyori.adventure.text.Component.text("Bad duration",
                net.kyori.adventure.text.format.NamedTextColor.RED);
        var messages = io.papermc.paper.command.brigadier.MessageComponentSerializer.message();
        check(messages.deserialize(messages.serialize(text)).equals(text) && messages.serialize(text).getString().equals("Bad duration"),
                "message component serializer");
        // InvSee++ lists the saved players by PlayerDataStorage's folder, which NMS mode sets from
        // the main world's folder before the worlds load.
        check(Layer.server.getWorlds().isEmpty() && Layer.server.getLevelDirectory().equals(java.nio.file.Path.of("world")),
                "main world folder before the worlds load");
        // WorldGuard asks who lit an exploding creeper; Vanilla does not record it.
        org.bukkit.entity.Creeper creeper = (org.bukkit.entity.Creeper) VEntity.create((VWorld) world, UUID.randomUUID(),
                org.bukkit.entity.EntityType.CREEPER);
        check(creeper.getIgniter() == null, "Creeper.getIgniter");
    }

    private interface SyntaxCall {
        void run() throws com.mojang.brigadier.exceptions.CommandSyntaxException;
    }

    private static boolean throwsSyntax(SyntaxCall call) {
        try {
            call.run();
            return false;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return true;
        }
    }

    private record TestRecipe(org.bukkit.NamespacedKey getKey) implements org.bukkit.inventory.Recipe, org.bukkit.Keyed {
        @Override
        public org.bukkit.inventory.ItemStack getResult() {
            return null;
        }
    }
}
