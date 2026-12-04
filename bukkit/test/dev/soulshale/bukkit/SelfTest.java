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
        apiGaps();
        // WorldEdit's and FAWE's click debouncer reads the tick in every PlayerInteractEvent: unimplemented,
        // it threw before the wand cancelled the left click, and the block broke.
        check(!java.lang.reflect.Modifier.isAbstract(VServer.class.getDeclaredMethod("getCurrentTick").getModifiers()),
                "Server.getCurrentTick is implemented");
        check(Layer.server.getPluginCommand("none") == null, "no commands");
        scoreboards();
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
    private static void apiGaps() throws Exception {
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
