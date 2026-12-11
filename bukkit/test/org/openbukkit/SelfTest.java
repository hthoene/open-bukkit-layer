// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.io.File;
import java.io.InputStream;
import java.util.UUID;
import java.util.jar.JarFile;
import org.bukkit.Material;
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

    /** #721: a broken bukkit.yml is reported with its line and what plugins get instead. */
    private static void configFiles() throws Exception {
        String report = null;
        try {
            new org.bukkit.configuration.file.YamlConfiguration()
                    .loadFromString("settings:\n  allow-end: true\naliases: x\n  : : [ broken\n\t- yaml\n");
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            report = ConfigFiles.message("bukkit.yml", e);
        }
        check(
                report != null
                        && report.startsWith("Could not load bukkit.yml: it is no valid YAML (line 4, column ")
                        && report.contains("no world generators"),
                "broken bukkit.yml reported: " + report);
        check(
                ConfigFiles.load(new File("no-such-dir/bukkit.yml"))
                        .getKeys(false)
                        .isEmpty(),
                "missing file read as empty");
    }

    /**
     * #709: every plugin message path keeps colours, hex colours, bold/italic and click/hover in
     * the JSON sent to players; the console gets them as section-sign codes, hex as {@code §x§r§r§g§g§b§b}
     * (#711, the server log turns them into terminal colours); the default worlds have Paper's
     * names and keys (Chunky prints {@code World.getKey()}, so {@code minecraft:overworld} as on Paper).
     */
    private static void messagePaths() throws Throwable {
        // sendMessage(String) / broadcastMessage with section-sign codes (Essentials, most plugins).
        String legacy = Texts.legacyJson(
                "\u00a72[P] \u00a7lbold \u00a7r\u00a7oit \u00a7x\u00a71\u00a72\u00a73\u00a74\u00a75\u00a76hex");
        check(
                legacy.contains("\"dark_green\"")
                        && legacy.contains("\"bold\":true")
                        && legacy.contains("\"italic\":true")
                        && legacy.contains("#123456"),
                "sendMessage(String) keeps colours, styles and hex: " + legacy);
        // ChatColor.translateAlternateColorCodes('&', ...) before sendMessage(String).
        String amp = Texts.legacyJson(org.bukkit.ChatColor.translateAlternateColorCodes('&', "&cred &aok"));
        check(
                amp.contains("\"red\"") && amp.contains("\"green\""),
                "&-codes translated by ChatColor keep colours: " + amp);
        check(Texts.json(Texts.legacy("\u00a7ehi")).contains("\"yellow\""), "broadcastMessage(String) keeps colours");
        // sendMessage(Component): legacy '&' with hex (Chunky), MiniMessage with click/hover (LuckPerms, WorldEdit).
        String chunky = Texts.json(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder()
                .character('&')
                .hexColors()
                .build()
                .deserialize("&2chunky &#abcdefhex"));
        check(
                chunky.contains("\"dark_green\"") && chunky.contains("#ABCDEF"),
                "sendMessage(Component) from &-codes: " + chunky);
        String mini = Texts.json(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                .deserialize("<click:run_command:'/help'><hover:show_text:'<red>tip'><b>click</b></hover></click>"
                        + " <#abcdef>hex"));
        check(
                mini.contains("\"click_event\"")
                        && mini.contains("\"run_command\"")
                        && mini.contains("\"hover_event\"")
                        && mini.contains("\"bold\":true")
                        && mini.contains("#ABCDEF"),
                "sendMessage(Component) MiniMessage: " + mini);
        // spigot().sendMessage(BaseComponent) (Bungee chat).
        var bungee = new net.md_5.bungee.api.chat.TextComponent("b");
        bungee.setColor(net.md_5.bungee.api.ChatColor.of("#FF8800"));
        bungee.setItalic(true);
        bungee.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                net.md_5.bungee.api.chat.ClickEvent.Action.OPEN_URL, "https://example.org"));
        bungee.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.hover.content.Text("tip")));
        String bj = Texts.json(Texts.bungee(bungee));
        check(
                bj.contains("#FF8800")
                        && bj.contains("\"italic\":true")
                        && bj.contains("\"open_url\"")
                        && bj.contains("\"hover_event\""),
                "spigot().sendMessage(BaseComponent) keeps style and events: " + bj);
        // Console (#711): colours and hex as section-sign codes, also through ComponentLogger.
        String console = Texts.console(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                .deserialize("<dark_green>[P] <b>bold</b> <#abcdef>hex"));
        check(
                console.contains("\u00a72[P] ")
                        && console.contains("\u00a7lbold")
                        && console.contains("\u00a7x\u00a7a\u00a7b\u00a7c\u00a7d\u00a7e\u00a7fhex"),
                "console colours: " + console);
        Class<?> loggers = net.kyori.adventure.text.logger.slf4j.ComponentLoggerProvider.class;
        check(
                java.util.ServiceLoader.load(
                                        net.kyori.adventure.text.logger.slf4j.ComponentLoggerProvider.class,
                                        loggers.getClassLoader())
                                .findFirst()
                                .orElse(null)
                        instanceof Texts.ConsoleLoggers,
                "ComponentLogger serializes through the layer's console serializer");
        // Default world names and keys as on Paper.
        String[][] worlds = {
            {"minecraft:overworld", "world"},
            {"minecraft:the_nether", "world_nether"},
            {"minecraft:the_end", "world_the_end"},
            {"minecraft:mining", "mining"}
        };
        for (String[] w : worlds) {
            VWorld world = (VWorld) VWorld.NEW.invokeExact(0, w[0]);
            check(
                    world.getName().equals(w[1]) && world.getKey().toString().equals(w[0]),
                    "world " + w[0] + " is named " + w[1]);
        }
    }

    /**
     * #730: compost chances from Vanilla's providers, item JSON, registry key sets and tags, the
     * scheduler's refused BukkitRunnable overloads, effects of a type, and that the other new
     * methods are implemented (they read the server's data).
     */
    private static void apiGaps730() throws Throwable {
        String provider =
                "{\"type\":\"minecraft:number_dispatcher\",\"cases\":[{\"condition\":{\"type\":\"minecraft:match_block\","
                    + "\"blocks\":\"minecraft:composter\",\"state\":{\"level\":\"0\"}},\"value\":1}],\"default\":{\"type\":"
                    + "\"minecraft:weighted_list\",\"distribution\":[{\"data\":1,\"weight\":30},{\"data\":0,\"weight\":70}]}}";
        check(
                Math.abs(ItemDefaults.chance(com.google.gson.JsonParser.parseString(provider)) - 0.3f) < 1e-6
                        && ItemDefaults.chance(com.google.gson.JsonParser.parseString("1")) == 1f
                        && ItemDefaults.chance(
                                        com.google.gson.JsonParser.parseString("{\"type\":\"constant\",\"value\":0}"))
                                == 0f,
                "compost chance of Vanilla's providers (low: 0.3, always_add_one: 1)");
        Object nbt = Snbt.parse(
                "{id:\"minecraft:stone\",count:2,components:{\"minecraft:custom_data\":{u:[I;1,2,3,4],f:1.5d,b:1b}}}");
        com.google.gson.JsonElement json = Snbt.json(nbt);
        check(
                json.getAsJsonObject()
                                .getAsJsonObject("components")
                                .getAsJsonObject("minecraft:custom_data")
                                .getAsJsonArray("u")
                                .size()
                        == 4,
                "int arrays as JSON arrays: " + json);
        check(
                Snbt.write(Snbt.fromJson(json))
                        .equals(
                                "{id:\"minecraft:stone\",count:2,components:{\"minecraft:custom_data\":{u:[1,2,3,4],f:1.5d,b:true}}}"),
                "item JSON back to SNBT: " + Snbt.write(Snbt.fromJson(json)));
        var keys = io.papermc.paper.registry.set.RegistrySet.keySet(
                io.papermc.paper.registry.RegistryKey.ITEM,
                io.papermc.paper.registry.TypedKey.create(
                        io.papermc.paper.registry.RegistryKey.ITEM, net.kyori.adventure.key.Key.key("stick")));
        var tagCtor = Class.forName("org.openbukkit.registry.VRegistry$RegistryTag")
                .getDeclaredConstructor(
                        io.papermc.paper.registry.RegistryKey.class,
                        io.papermc.paper.registry.tag.TagKey.class,
                        java.util.List.class);
        tagCtor.setAccessible(true);
        var tag = (io.papermc.paper.registry.tag.Tag<?>) tagCtor.newInstance(
                io.papermc.paper.registry.RegistryKey.ITEM,
                io.papermc.paper.registry.tag.TagKey.create(
                        io.papermc.paper.registry.RegistryKey.ITEM, "minecraft:test"),
                java.util.List.copyOf(keys.values()));
        @SuppressWarnings({"unchecked", "rawtypes"})
        boolean holds = ((io.papermc.paper.registry.tag.Tag) tag)
                .contains(keys.values().iterator().next());
        check(
                holds && tag.tagKey().key().asString().equals("minecraft:test") && tag.size() == 1,
                "registry tags hold their entries' keys");
        org.bukkit.scheduler.BukkitRunnable runnable = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {}
        };
        boolean refused;
        try {
            Layer.server.getScheduler().runTaskTimer(null, runnable, 0L, 1L);
            refused = false;
        } catch (UnsupportedOperationException e) {
            refused = "Use BukkitRunnable#runTaskTimer(Plugin, long, long)".equals(e.getMessage());
        }
        check(refused, "BukkitScheduler's BukkitRunnable overloads refuse as on Paper");
        Class<?> effect = Impl.of(Class.forName("org.openbukkit.registry.KeyedClasses$Effect"));
        var ctor = effect.getDeclaredConstructor(org.bukkit.NamespacedKey.class, String.class);
        ctor.setAccessible(true);
        var speed = (org.bukkit.potion.PotionEffectType)
                ctor.newInstance(org.bukkit.NamespacedKey.minecraft("speed"), "effect.minecraft.speed");
        var heal = (org.bukkit.potion.PotionEffectType) ctor.newInstance(
                org.bukkit.NamespacedKey.minecraft("instant_health"), "effect.minecraft.instant_health");
        check(
                speed.createEffect(200, 1).getDuration() == 200
                        && speed.createEffect(200, 1).getAmplifier() == 1
                        && heal.createEffect(200, 0).getDuration() == 1,
                "PotionEffectType.createEffect (instant effects: 1 tick)");
        String[][] implemented = {
            {
                "org.openbukkit.registry.VItemType",
                "isFuel",
                "getBurnDuration",
                "getCompostChance",
                "getDefaultData",
                "hasDefaultData",
                "getDefaultDataTypes",
                "getItemMetaClass",
                "getCreativeCategory"
            },
            {"org.openbukkit.registry.VBlockType", "isInteractable"},
            {
                "org.openbukkit.registry.KeyedClasses$Ench",
                "displayName",
                "description",
                "getSupportedItems",
                "getPrimaryItems",
                "getExclusiveWith"
            },
            {"org.openbukkit.registry.KeyedClasses$Instrument", "getDuration", "getRange", "getSound", "description"},
            {"org.openbukkit.registry.KeyedClasses$Struct", "getStructureType"},
            {"org.openbukkit.VInventoryView", "setProperty"},
            {"org.openbukkit.VUnsafe", "serializeItemAsJson", "deserializeItemFromJson"},
            {"org.openbukkit.VTileKinds$VSpawner", "getCreatureTypeName", "setCreatureTypeByName"},
        };
        for (String[] c : implemented) {
            Class<?> type = Class.forName(c[0]);
            for (int i = 1; i < c.length; i++) {
                String name = c[i];
                // Declared methods only: the supertypes of block states reference Mojang's classes, absent here.
                check(
                        java.util.Arrays.stream(type.getDeclaredMethods())
                                .anyMatch(m -> m.getName().equals(name)
                                        && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())),
                        c[0] + "." + name + " is implemented");
            }
        }
        for (String name : new String[] {"restart", "reloadPermissions"}) {
            check(
                    !java.lang.reflect.Modifier.isAbstract(
                            VServerPaper.class.getDeclaredMethod(name).getModifiers()),
                    "Server." + name + " is implemented");
        }
        check(
                !java.lang.reflect.Modifier.isAbstract(VPlayerGaps.class
                        .getDeclaredMethod("setSendViewDistance", int.class)
                        .getModifiers()),
                "Player.setSendViewDistance is implemented");
    }

    /**
     * #736: the mob states of entities 1.12 and the built-in registry facts of data 1.5 reach the
     * server; what the layer answers itself (guardian kinds, Paper's refused legacy setters).
     */
    @SuppressWarnings("deprecation")
    private static void apiGaps736(VWorld world) throws Throwable {
        var fox = (org.bukkit.entity.Fox) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.FOX);
        var cat = (org.bukkit.entity.Cat) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.CAT);
        var wolf = (org.bukkit.entity.Wolf) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.WOLF);
        var bee = (org.bukkit.entity.Bee) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.BEE);
        var witch =
                (org.bukkit.entity.Witch) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.WITCH);
        var panda =
                (org.bukkit.entity.Panda) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.PANDA);
        var creaking = (org.bukkit.entity.Creaking)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.CREAKING);
        var armadillo = (org.bukkit.entity.Armadillo)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ARMADILLO);
        var cod = (io.papermc.paper.entity.SchoolableFish)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.COD);
        var trident = (org.bukkit.entity.Trident)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.TRIDENT);
        var bolt = (org.bukkit.entity.LightningStrike)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.LIGHTNING_BOLT);
        var guardian = (org.bukkit.entity.Guardian)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.GUARDIAN);
        var elder = (org.bukkit.entity.Guardian)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ELDER_GUARDIAN);
        var endermite = (org.bukkit.entity.Endermite)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ENDERMITE);
        var skeleton = (org.bukkit.entity.Skeleton)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.SKELETON);
        var horse =
                (org.bukkit.entity.Horse) VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.HORSE);
        check(
                wired(fox::isInterested)
                        && wired(() -> fox.setLeaping(true))
                        && wired(cat::isLyingDown)
                        && wired(wolf::isWet)
                        && wired(bee::isRolling)
                        && wired(witch::isDrinkingPotion)
                        && wired(panda::getUnhappyTicks)
                        && wired(creaking::isActive)
                        && wired(armadillo::rollUp)
                        && wired(cod::getSchoolSize)
                        && wired(guardian::isMoving)
                        && wired(trident::getLoyaltyLevel)
                        && wired(bolt::getFlashCount),
                "mob states reach entities 1.12");
        check(
                !guardian.isElder()
                        && elder.isElder()
                        && guardian.getLaserDuration() == 80
                        && elder.getLaserDuration() == 60
                        && refuses(() -> guardian.setElder(true), UnsupportedOperationException.class),
                "guardian kinds are entity types, laser durations as Vanilla");
        endermite.setPlayerSpawned(true);
        check(
                !endermite.isPlayerSpawned()
                        && refuses(
                                () -> skeleton.setSkeletonType(org.bukkit.entity.Skeleton.SkeletonType.WITHER),
                                UnsupportedOperationException.class)
                        && refuses(
                                () -> horse.setVariant(org.bukkit.entity.Horse.Variant.MULE),
                                UnsupportedOperationException.class)
                        && refuses(() -> trident.setLoyaltyLevel(128), IllegalArgumentException.class),
                "Paper's legacy entity setters refuse, trident loyalty range");
        Class<?> effect = Impl.of(Class.forName("org.openbukkit.registry.KeyedClasses$Effect"));
        var ctor = effect.getDeclaredConstructor(org.bukkit.NamespacedKey.class, String.class);
        ctor.setAccessible(true);
        var speed = (org.bukkit.potion.PotionEffectType)
                ctor.newInstance(org.bukkit.NamespacedKey.minecraft("speed"), "effect.minecraft.speed");
        check(wired(speed::getColor) && wired(speed::getEffectAttributes), "mob effect facts reach data 1.5");
        String[][] implemented = {
            {"org.openbukkit.VMenuViews$Loom", "getSelectablePatterns"},
            {"org.openbukkit.VMenuViews$Stonecutter", "getRecipes", "getRecipeAmount"},
            {"org.openbukkit.registry.KeyedClasses$Rule", "getDefaultValue"},
            {"org.openbukkit.registry.KeyedClasses$Event", "getRange", "getVibrationLevel"},
        };
        for (String[] c : implemented) {
            Class<?> type = Class.forName(c[0], false, SelfTest.class.getClassLoader());
            for (int i = 1; i < c.length; i++) {
                String name = c[i];
                check(
                        java.util.Arrays.stream(type.getMethods())
                                .anyMatch(m -> m.getName().equals(name)
                                        && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())),
                        c[0] + "." + name + " is implemented");
            }
        }
    }

    /** Part D of #550: player borders, enchantment levels, and the new block data, boss bar and piston methods. */
    private static void apiPartD() throws ReflectiveOperationException {
        var border = new VPlayerBorders.Virtual();
        check(
                border.getWorld() == null
                        && border.getSize() == border.getMaxSize()
                        && border.getWarningTimeTicks() == 300
                        && border.getWarningTime() == 15
                        && border.getDamageAmount() == 0.2,
                "a player border starts as Vanilla's");
        border.setCenter(10, -10);
        border.setSize(20);
        check(
                border.isInside(new org.bukkit.Location(null, 0, 64, -10))
                        && !border.isInside(new org.bukkit.Location(null, 20, 64, -10))
                        && border.getCenter().getX() == 10,
                "a player border: min inclusive, max exclusive, in every world");
        boolean refused = false;
        try {
            border.setSize(0.5);
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        border.reset();
        check(
                refused
                        && border.getSize() == border.getMaxSize()
                        && border.getCenter().getX() == 0,
                "a player border's limits and reset");
        var json = com.google.gson.JsonParser.parseString(
                        "[{\"type\":\"minecraft:levels_squared\",\"added\":1},{\"type\":\"linear\",\"base\":2,\"per_level_above_first\":3},"
                            + "{\"type\":\"minecraft:clamped\",\"value\":{\"type\":\"linear\",\"base\":1,\"per_level_above_first\":4},\"min\":0,\"max\":6},"
                            + "{\"type\":\"minecraft:lookup\",\"values\":[1,5],\"fallback\":9},4]")
                .getAsJsonArray();
        check(
                BlockFacts.levelValue(json.get(0), 3) == 10
                        && BlockFacts.levelValue(json.get(1), 3) == 8
                        && BlockFacts.levelValue(json.get(2), 3) == 6
                        && BlockFacts.levelValue(json.get(3), 2) == 5
                        && BlockFacts.levelValue(json.get(3), 3) == 9
                        && BlockFacts.levelValue(json.get(4), 7) == 4,
                "Vanilla's level-based values (Efficiency's mining speed)");
        check(BlockFacts.destroySpeed(null, 0, true) == 1.0f, "no tool breaks at speed 1");
        Class<?> data = VBlockData.class;
        for (String m : new String[] {"isFaceSturdy", "isSupported", "getCollisionShape", "getDestroySpeed"}) {
            check(
                    java.util.Arrays.stream(data.getDeclaredMethods())
                            .anyMatch(x ->
                                    x.getName().equals(m) && !java.lang.reflect.Modifier.isAbstract(x.getModifiers())),
                    "BlockData." + m + " is implemented");
        }
        check(
                VEntityMobs.KWither.class.getMethod("getBossBar").isDefault()
                        && VEntityState.KEnderDragon.class
                                .getMethod("getBossBar")
                                .isDefault(),
                "Boss.getBossBar of withers and dragons");
        check(
                io.papermc.paper.block.MovingPiston.class.isAssignableFrom(VMovingPiston.class)
                        && !java.lang.reflect.Modifier.isAbstract(
                                VMovingPiston.class.getMethod("getDirection").getModifiers()),
                "moving pistons are block states");
        check(
                !java.lang.reflect.Modifier.isAbstract(
                                BlockProperties.class.getMethod("getInstrument").getModifiers())
                        && !java.lang.reflect.Modifier.isAbstract(BlockProperties.class
                                .getMethod("getPotentSulfurState")
                                .getModifiers()),
                "note block instruments and potent sulfur states");
    }

    /** Block facts (#550): faces as the plugin ABI numbers them, collision shapes relative to the block. */
    private static void blockFacts() {
        check(
                BlockFacts.face(org.bukkit.block.BlockFace.DOWN) == 0
                        && BlockFacts.face(org.bukkit.block.BlockFace.EAST) == 5
                        && BlockFacts.face(org.bukkit.block.BlockFace.SELF) == -1,
                "block faces in Vanilla's direction order");
        var shape = new BlockFacts.Shape(java.util.List.of(new org.bukkit.util.BoundingBox(0, 0, 0, 1, 0.5, 1)));
        check(
                shape.overlaps(new org.bukkit.util.BoundingBox(0.2, 0.2, 0.2, 0.4, 0.4, 0.4))
                        && !shape.overlaps(new org.bukkit.util.BoundingBox(0.2, 0.6, 0.2, 0.4, 0.9, 0.4)),
                "collision shape overlaps");
        shape.getBoundingBoxes().iterator().next().expand(1);
        check(shape.getBoundingBoxes().iterator().next().getMaxY() == 0.5, "collision shape hands out copies");
    }

    /**
     * Plugin menus (#549): the window type of each inventory type and the click types and
     * actions as Paper derives them (the inventory types themselves need the server's registries).
     */
    private static void menus() {
        check(
                VCustomInventory.menuType("CHEST", 54).equals("minecraft:generic_9x6")
                        && VCustomInventory.menuType("CHEST", 9).equals("minecraft:generic_9x1")
                        && VCustomInventory.menuType("BARREL", 27).equals("minecraft:generic_9x3")
                        && VCustomInventory.menuType("ENDER_CHEST", 27).equals("minecraft:generic_9x3")
                        && VCustomInventory.menuType("PLAYER", 41).equals("minecraft:generic_9x5")
                        && VCustomInventory.menuType("HOPPER", 5).equals("minecraft:hopper")
                        && VCustomInventory.menuType("DROPPER", 9).equals("minecraft:generic_3x3")
                        && VCustomInventory.menuType("SHULKER_BOX", 27).equals("minecraft:shulker_box"),
                "window type of plugin inventories");
        check(
                WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.PICKUP, 0, 3)
                                == org.bukkit.event.inventory.ClickType.LEFT
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.PICKUP, 1, 3)
                                == org.bukkit.event.inventory.ClickType.RIGHT
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.PICKUP, 0, -999)
                                == org.bukkit.event.inventory.ClickType.WINDOW_BORDER_LEFT
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.QUICK_MOVE, 0, 3)
                                == org.bukkit.event.inventory.ClickType.SHIFT_LEFT
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.SWAP, 4, 3)
                                == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.SWAP, 40, 3)
                                == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.THROW, 1, 3)
                                == org.bukkit.event.inventory.ClickType.CONTROL_DROP
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.PICKUP_ALL, 0, 3)
                                == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK
                        && WorldEvents.clickType(org.openbukkit.abi.SoulEvents.click.CLONE, 2, 3)
                                == org.bukkit.event.inventory.ClickType.MIDDLE,
                "click types of menu clicks");
        check(
                WorldEvents.action(org.bukkit.event.inventory.ClickType.LEFT, null, null, 3)
                                == org.bukkit.event.inventory.InventoryAction.NOTHING
                        && WorldEvents.action(org.bukkit.event.inventory.ClickType.NUMBER_KEY, null, null, 3)
                                == org.bukkit.event.inventory.InventoryAction.HOTBAR_SWAP
                        && WorldEvents.action(org.bukkit.event.inventory.ClickType.SHIFT_LEFT, null, null, 3)
                                == org.bukkit.event.inventory.InventoryAction.NOTHING
                        && WorldEvents.action(org.bukkit.event.inventory.ClickType.DOUBLE_CLICK, null, null, 3)
                                == org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR,
                "click actions of empty slots");
    }

    /** Map canvases (#550): unset pixels show what earlier renderers drew; text draws pixels. */
    private static void mapCanvases() {
        VMapCanvas canvas = new VMapCanvas(null);
        canvas.setPixel(1, 0, (byte) 34);
        byte[] image = new byte[128 * 128];
        image[0] = 12;
        canvas.drawOnto(image);
        check(image[0] == 12 && image[1] == 34 && canvas.getPixel(0, 0) == -1, "map canvas draws only its own pixels");
        canvas.drawText(0, 10, org.bukkit.map.MinecraftFont.Font, "Hi");
        int drawn = 0;
        for (int y = 10; y < 20; y++) {
            for (int x = 0; x < 20; x++) {
                drawn += canvas.getPixel(x, y) == org.bukkit.map.MapPalette.DARK_GRAY ? 1 : 0;
            }
        }
        check(drawn > 5, "map canvas draws text");
        java.util.Map<String, Object> components = new java.util.LinkedHashMap<>();
        components.put("minecraft:lore", java.util.List.of());
        VUnsafe.parseComponents("[custom_name='{\"text\":\"x\"}', !lore, minecraft:max_stack_size=5]", components);
        check(
                components.get("minecraft:max_stack_size").equals(5)
                        && components.containsKey("!minecraft:lore")
                        && !components.containsKey("minecraft:lore")
                        && components.containsKey("minecraft:custom_name"),
                "item components in the item argument's syntax");
    }

    /** Typed views of server menus (#550): every method of their view interface is implemented. */
    private static void menuViews() {
        java.util.Map<String, Class<?>> views = java.util.Map.of(
                "minecraft:anvil",
                org.bukkit.inventory.view.AnvilView.class,
                "minecraft:beacon",
                org.bukkit.inventory.view.BeaconView.class,
                "minecraft:brewing_stand",
                org.bukkit.inventory.view.BrewingStandView.class,
                "minecraft:crafter_3x3",
                org.bukkit.inventory.view.CrafterView.class,
                "minecraft:enchantment",
                org.bukkit.inventory.view.EnchantmentView.class,
                "minecraft:smoker",
                org.bukkit.inventory.view.FurnaceView.class,
                "minecraft:lectern",
                org.bukkit.inventory.view.LecternView.class,
                "minecraft:loom",
                org.bukkit.inventory.view.LoomView.class,
                "minecraft:merchant",
                org.bukkit.inventory.view.MerchantView.class,
                "minecraft:stonecutter",
                org.bukkit.inventory.view.StonecutterView.class);
        java.util.Set<String> open = java.util.Set.of("getSelectablePatterns", "getRecipes", "getRecipeAmount");
        for (var e : views.entrySet()) {
            Class<?> c = VMenuViews.viewClass(e.getKey());
            check(c != null && e.getValue().isAssignableFrom(c), e.getKey() + " has its typed view");
            for (java.lang.reflect.Method m : e.getValue().getDeclaredMethods()) {
                if (m.isDefault() || open.contains(m.getName())) {
                    continue;
                }
                try {
                    var impl = c.getMethod(m.getName(), m.getParameterTypes());
                    check(
                            !java.lang.reflect.Modifier.isAbstract(impl.getModifiers()),
                            e.getValue().getSimpleName() + "." + m.getName() + " is implemented");
                } catch (NoSuchMethodException x) {
                    check(false, e.getValue().getSimpleName() + "." + m.getName() + " is implemented");
                }
            }
        }
        check(VMenuViews.viewClass("minecraft:generic_9x3") == null, "chests have the plain view");
        check(
                org.bukkit.inventory.AnvilInventory.class.isAssignableFrom(VMenuViews.AnvilSlots.class),
                "anvil slots are an AnvilInventory");
        check(
                Integer.valueOf(org.openbukkit.abi.SoulEvents.event.ANVIL_PREPARE)
                        .equals(Events.KINDS.get("org/bukkit/event/inventory/PrepareAnvilEvent")),
                "PrepareAnvilEvent comes from the anvil");
    }

    /** Menu types (#550): the view classes and which menus plugins may build. */
    private static void menuTypes(Player player) {
        var chest = VMenuTypes.create(org.bukkit.NamespacedKey.minecraft("generic_9x3"));
        var anvil = VMenuTypes.create(org.bukkit.NamespacedKey.minecraft("anvil"));
        var furnace = VMenuTypes.create(org.bukkit.NamespacedKey.minecraft("furnace"));
        check(
                anvil.getInventoryViewClass() == org.bukkit.inventory.view.AnvilView.class
                        && chest.getInventoryViewClass() == org.bukkit.inventory.InventoryView.class
                        && anvil.typed(org.bukkit.inventory.view.AnvilView.class) == anvil
                        && chest.typed() == chest
                        && anvil.equals(VMenuTypes.create(org.bukkit.NamespacedKey.minecraft("anvil"))),
                "menu type classes");
        try {
            chest.typed(org.bukkit.inventory.view.AnvilView.class);
            check(false, "a chest is no anvil");
        } catch (IllegalArgumentException expected) {
            check(true, "a chest is no anvil");
        }
        // Building views needs InventoryType, which needs the server's registries: only the type mapping here.
        check(
                VMenuTypes.workstation("anvil").equals("container.repair")
                        && VMenuTypes.workstation("furnace") == null
                        && VMenuTypes.workstation("generic_9x3") == null,
                "workstations plugins may open");
        try {
            furnace.create(player, net.kyori.adventure.text.Component.empty());
            check(false, "plugins cannot make furnace menus");
        } catch (UnsupportedOperationException expected) {
            check(true, "plugins cannot make furnace menus");
        }
    }

    /** Registry entry builders of the data-driven registries (#550) as Vanilla's data pack JSON. */
    private static void registryBuilders() {
        var painting = (io.papermc.paper.registry.data.PaintingVariantRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.PAINTING_VARIANT);
        painting.width(2)
                .height(1)
                .assetId(net.kyori.adventure.key.Key.key("test:wave"))
                .title(net.kyori.adventure.text.Component.text("Wave"));
        check(
                ((RegistryEntries.Builder) painting)
                                .json()
                                .toString()
                                .equals("{\"width\":2,\"height\":1,\"asset_id\":\"test:wave\",\"title\":\"Wave\"}")
                        && painting.width() == 2
                        && painting.author() == null,
                "painting variant JSON: " + ((RegistryEntries.Builder) painting).json());
        var damage = (io.papermc.paper.registry.data.DamageTypeRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE);
        damage.messageId("zap")
                .exhaustion(0.1F)
                .damageScaling(org.bukkit.damage.DamageScaling.ALWAYS)
                .deathMessageType(org.bukkit.damage.DeathMessageType.FALL_VARIANTS)
                .damageEffect(org.bukkit.damage.DamageEffect.THORNS);
        check(
                ((RegistryEntries.Builder) damage)
                                .json()
                                .toString()
                                .equals(
                                        "{\"message_id\":\"zap\",\"exhaustion\":0.1,\"scaling\":\"always\",\"death_message_type\":\"fall_variants\",\"effects\":\"thorns\"}")
                        && damage.damageScaling() == org.bukkit.damage.DamageScaling.ALWAYS
                        && damage.damageEffect() == org.bukkit.damage.DamageEffect.THORNS,
                "damage type JSON");
        var wolf = (io.papermc.paper.registry.data.WolfVariantRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.WOLF_VARIANT);
        wolf.wildClientTextureAsset(io.papermc.paper.registry.data.client.ClientTextureAsset.clientTextureAsset(
                        "test:entity/wolf/w"))
                .babyTameClientTextureAsset(io.papermc.paper.registry.data.client.ClientTextureAsset.clientTextureAsset(
                        "test:entity/wolf/t"));
        check(
                ((RegistryEntries.Builder) wolf)
                                .json()
                                .toString()
                                .equals(
                                        "{\"assets\":{\"wild\":\"test:entity/wolf/w\"},\"baby_assets\":{\"tame\":\"test:entity/wolf/t\"}}")
                        && wolf.wildClientTextureAsset().identifier().asString().equals("test:entity/wolf/w"),
                "wolf variant JSON");
        var song = (io.papermc.paper.registry.data.JukeboxSongRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.JUKEBOX_SONG);
        song.soundEvent(io.papermc.paper.registry.TypedKey.create(
                        io.papermc.paper.registry.RegistryKey.SOUND_EVENT, "test:song"))
                .lengthInSeconds(12)
                .comparatorOutput(3);
        check(
                ((RegistryEntries.Builder) song)
                                .json()
                                .toString()
                                .equals(
                                        "{\"sound_event\":\"test:song\",\"length_in_seconds\":12.0,\"comparator_output\":3}")
                        && song.soundEvent()
                                instanceof io.papermc.paper.registry.holder.RegistryHolder.Reference<?, ?> ref
                        && ref.key().key().asString().equals("test:song"),
                "jukebox song JSON");
        var horn = (io.papermc.paper.registry.data.InstrumentRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.INSTRUMENT);
        horn.soundEvent(f -> f.empty()
                        .location(net.kyori.adventure.key.Key.key("test:horn"))
                        .fixedRange(64.0F))
                .duration(7)
                .range(256);
        check(
                ((RegistryEntries.Builder) horn)
                        .json()
                        .toString()
                        .equals(
                                "{\"sound_event\":{\"sound_id\":\"test:horn\",\"range\":64.0},\"use_duration\":7.0,\"range\":256.0}"),
                "instrument with an inline sound event");
        var timeline = (io.papermc.paper.registry.data.TimelineRegistryEntry.Builder)
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.TIMELINE);
        timeline.periodTicks(24000)
                .addTimeMarker(net.kyori.adventure.key.Key.key("test:dawn"), 0, false)
                .addTimeMarker(net.kyori.adventure.key.Key.key("test:noon"), 6000, true);
        check(
                timeline.timeMarkers()
                                .get(net.kyori.adventure.key.Key.key("test:noon"))
                                .showInCommands()
                        && timeline.timeMarkers()
                                        .get(net.kyori.adventure.key.Key.key("test:dawn"))
                                        .ticks()
                                == 0
                        && timeline.periodTicks().getAsInt() == 24000
                        && timeline.clearPeriodTicks().periodTicks().isEmpty(),
                "timeline markers");
        check(
                RegistryBuilders.of(io.papermc.paper.registry.RegistryKey.GAME_EVENT) == null,
                "built-in registries take no entries");
    }

    /** Structure templates (#550): Vanilla's transforms, binary NBT and the template file format. */
    private static void structures() throws java.io.IOException {
        var cw = org.bukkit.block.structure.StructureRotation.CLOCKWISE_90;
        var none = org.bukkit.block.structure.Mirror.NONE;
        check(
                java.util.Arrays.equals(VStructures.transform(2, 5, none, cw), new int[] {-5, 2})
                        && java.util.Arrays.equals(
                                VStructures.transform(
                                        2,
                                        5,
                                        org.bukkit.block.structure.Mirror.LEFT_RIGHT,
                                        org.bukkit.block.structure.StructureRotation.NONE),
                                new int[] {2, -5})
                        && java.util.Arrays.equals(
                                VStructures.transform(
                                        2,
                                        5,
                                        org.bukkit.block.structure.Mirror.FRONT_BACK,
                                        org.bukkit.block.structure.StructureRotation.COUNTERCLOCKWISE_90),
                                new int[] {5, 2})
                        && java.util.Arrays.equals(
                                VStructures.transform(0.25, 0.5, none, cw), new double[] {0.5, 0.25}),
                "structure transforms as Vanilla's");
        java.util.Map<String, Object> nbt = new java.util.LinkedHashMap<>(Snbt.compound(
                "{a:1b,b:2s,c:3,d:4L,e:1.5f,f:2.5d,g:\"x\",h:[1,2],i:{j:[B;1b,2b]},k:[I;7],l:[L;8L],m:[]}"));
        check(
                Snbt.write(BinaryNbt.read(BinaryNbt.write(nbt))).equals(Snbt.write(nbt)),
                "binary NBT written and read back");
        var manager = Layer.server.getStructureManager();
        org.bukkit.structure.Structure s = manager.createStructure();
        check(
                s.getSize().equals(new org.bukkit.util.BlockVector(0, 0, 0))
                        && s.getPaletteCount() == 0
                        && s.getEntityCount() == 0,
                "a new structure is empty");
        var key = new org.bukkit.NamespacedKey("test", "pdc");
        s.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.STRING, "v");
        var bytes = new java.io.ByteArrayOutputStream();
        manager.saveStructure(bytes, s);
        org.bukkit.structure.Structure back =
                manager.loadStructure(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        check(
                "v".equals(back.getPersistentDataContainer().get(key, org.bukkit.persistence.PersistentDataType.STRING))
                        && back.getPaletteCount() == 1
                        && back.getPalettes().get(0).getBlockCount() == 0,
                "structure files keep the persistent data");
        java.util.Map<String, Object> file = Snbt.compound("{size:[2,1,3],palette:[],blocks:[],"
                + "entities:[{pos:[0.5d,0.0d,1.5d],blockPos:[0,0,1],nbt:{id:\"minecraft:pig\"}}],DataVersion:1}");
        var loaded = VStructures.load(file);
        check(
                loaded.getSize().equals(new org.bukkit.util.BlockVector(2, 1, 3))
                        && loaded.getEntityCount() == 1
                        && Snbt.write(VStructures.save(loaded).get("entities"))
                                .equals(Snbt.write(file.get("entities"))),
                "structure template entities as Vanilla saves them");
        check(
                manager.registerStructure(key, s) == null
                        && manager.getStructure(key) == s
                        && manager.unregisterStructure(key) == s
                        && manager.getStructures().isEmpty(),
                "registered structures");
        check(
                manager.getStructureFile(key)
                        .getPath()
                        .endsWith(java.nio.file.Path.of("generated", "test", "structures", "pdc.nbt")
                                .toString()),
                "structure files under generated/<namespace>/structures");
    }

    /** Per-player features (#543): the Player methods of players 1.4 are implemented, none left to the stub. */
    private static void playerFeatures() throws NoSuchMethodException {
        check(VPlayerFakes.class.isAssignableFrom(VPlayer.class), "players implement the per-player features");
        Class<?> p = VPlayerFakes.class;
        java.util.List<java.lang.reflect.Method> methods = java.util.List.of(
                p.getMethod("sendBlockChange", org.bukkit.Location.class, org.bukkit.block.data.BlockData.class),
                p.getMethod("sendMultiBlockChange", java.util.Map.class),
                p.getMethod(
                        "sendSignChange",
                        org.bukkit.Location.class,
                        java.util.List.class,
                        org.bukkit.DyeColor.class,
                        boolean.class),
                p.getMethod(
                        "sendSignChange",
                        org.bukkit.Location.class,
                        String[].class,
                        org.bukkit.DyeColor.class,
                        boolean.class),
                p.getMethod("sendEquipmentChange", org.bukkit.entity.LivingEntity.class, java.util.Map.class),
                p.getMethod("getCooldown", org.bukkit.Material.class),
                p.getMethod("setCooldown", org.bukkit.inventory.ItemStack.class, int.class),
                p.getMethod("getCooldown", net.kyori.adventure.key.Key.class),
                p.getMethod("openBook", org.bukkit.inventory.ItemStack.class),
                p.getMethod("openSign", org.bukkit.block.Sign.class, org.bukkit.block.sign.Side.class),
                p.getMethod("openVirtualSign", io.papermc.paper.math.Position.class, org.bukkit.block.sign.Side.class),
                VPlayerMore.class.getMethod(
                        "addResourcePack",
                        java.util.UUID.class,
                        String.class,
                        byte[].class,
                        String.class,
                        boolean.class));
        for (java.lang.reflect.Method m : methods) {
            check(
                    !java.lang.reflect.Modifier.isAbstract(m.getModifiers()),
                    "Player." + m.getName() + " is implemented");
        }
    }

    /** Plugin scoreboards (#529): objectives, scores, display slots, teams; text as network NBT. */
    private static void scoreboards() {
        check(
                org.bukkit.scoreboard.Criteria.DUMMY.getName().equals("dummy")
                        && org.bukkit.scoreboard.Criteria.HEALTH.isReadOnly()
                        && org.bukkit.scoreboard.Criteria.HEALTH.getDefaultRenderType()
                                == org.bukkit.scoreboard.RenderType.HEARTS
                        && org.bukkit.scoreboard.Criteria.create("dummy") == org.bukkit.scoreboard.Criteria.DUMMY,
                "scoreboard criteria");
        org.bukkit.scoreboard.Scoreboard board =
                Layer.server.getScoreboardManager().getNewScoreboard();
        check(
                board != Layer.server.getScoreboardManager().getMainScoreboard()
                        && board != Layer.server.getScoreboardManager().getNewScoreboard(),
                "new scoreboards are their own");
        var side = board.registerNewObjective(
                "side", org.bukkit.scoreboard.Criteria.DUMMY, net.kyori.adventure.text.Component.text("Title"));
        try {
            board.registerNewObjective("side", "dummy", "again");
            check(false, "duplicate objective is rejected");
        } catch (IllegalArgumentException e) {
            check(true, "duplicate objective is rejected");
        }
        side.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
        side.getScore("line").setScore(7);
        side.getScore("other").customName(net.kyori.adventure.text.Component.text("x"));
        check(
                board.getObjective(org.bukkit.scoreboard.DisplaySlot.SIDEBAR) == side
                        && side.getDisplaySlot() == org.bukkit.scoreboard.DisplaySlot.SIDEBAR
                        && side.getScore("line").getScore() == 7
                        && side.getScore("line").isScoreSet()
                        && !side.getScore("none").isScoreSet()
                        && side.getScore("other").getScore() == 0
                        && board.getEntries().equals(java.util.Set.of("line", "other"))
                        && board.getScores("line").size() == 1
                        && board.getObjectivesByCriteria("dummy").contains(side),
                "objective scores and display slot");
        side.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME);
        board.resetScores("line");
        check(
                board.getObjective(org.bukkit.scoreboard.DisplaySlot.SIDEBAR) == null
                        && board.getObjective(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME) == side
                        && !side.getScore("line").isScoreSet(),
                "display slot moves, scores reset");
        side.unregister();
        try {
            side.getName();
            check(false, "unregistered objective throws");
        } catch (IllegalStateException e) {
            check(
                    board.getObjectives().isEmpty()
                            && board.getObjective(org.bukkit.scoreboard.DisplaySlot.BELOW_NAME) == null,
                    "unregistered objective throws and leaves its slot");
        }
        var red = board.registerNewTeam("red");
        var blue = board.registerNewTeam("blue");
        red.addEntry("Alex");
        blue.addEntry("Alex");
        red.setOption(
                org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);
        red.setColor(org.bukkit.ChatColor.RED);
        check(
                board.getEntryTeam("Alex") == blue
                        && !red.hasEntry("Alex")
                        && blue.getSize() == 1
                        && red.getColor() == org.bukkit.ChatColor.RED
                        && red.getNameTagVisibility() == org.bukkit.scoreboard.NameTagVisibility.HIDE_FOR_OWN_TEAM,
                "team entries move between teams, options");
        check(
                blue.removeEntry("Alex") && !blue.removeEntry("Alex") && board.getEntryTeam("Alex") == null,
                "team entry removal");
        ClientPackets.Buf b = new ClientPackets.Buf().component(net.kyori.adventure.text.Component.text("a"));
        check(java.util.Arrays.equals(b.out.toByteArray(), new byte[] {8, 0, 1, 'a'}), "plain text as an NBT string");
        b = new ClientPackets.Buf()
                .component(
                        net.kyori.adventure.text.Component.text("a", net.kyori.adventure.text.format.NamedTextColor.RED)
                                .append(net.kyori.adventure.text.Component.text("b")));
        byte[] nbt = b.out.toByteArray();
        check(
                nbt[0] == 10
                        && nbt[nbt.length - 1] == 0
                        && new String(nbt, java.nio.charset.StandardCharsets.UTF_8).contains("red"),
                "styled text as an NBT compound");
    }

    /** Block states of block entities (#529): the kind by block entity type, its data as the snapshot. */
    private static void blockStates() throws Throwable {
        VWorld world = (VWorld) VWorld.NEW.invokeExact(0, "minecraft:overworld");
        java.util.function.Function<String, java.util.Map<String, Object>> nbt = s -> Snbt.compound(s);
        var sign = VTileKinds.of(
                world,
                0,
                64,
                0,
                1,
                nbt.apply(
                        "{id:\"minecraft:sign\",front_text:{messages:[\"a\",{text:\"b\"},\"\",\"\"],color:\"red\",has_glowing_text:1b},is_waxed:0b}"));
        check(
                sign instanceof org.bukkit.block.Sign s
                        && !(sign instanceof org.bukkit.block.HangingSign)
                        && s.getSide(org.bukkit.block.sign.Side.FRONT)
                                .getLine(1)
                                .equals("b")
                        && s.getSide(org.bukkit.block.sign.Side.FRONT).isGlowingText()
                        && s.getSide(org.bukkit.block.sign.Side.FRONT).getColor() == org.bukkit.DyeColor.RED
                        && s.getSide(org.bukkit.block.sign.Side.BACK).getLine(0).isEmpty()
                        && !s.isWaxed(),
                "sign state reads both sides");
        var front = ((org.bukkit.block.Sign) sign).getSide(org.bukkit.block.sign.Side.FRONT);
        front.line(3, net.kyori.adventure.text.Component.text("d"));
        check(front.getLine(3).equals("d") && front.getLine(0).equals("a"), "sign line change keeps the other lines");
        check(
                VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:hanging_sign\"}"))
                        instanceof org.bukkit.block.HangingSign,
                "hanging sign state");
        var spawner = (org.bukkit.block.CreatureSpawner)
                VTileKinds.of(
                        world,
                        0,
                        64,
                        0,
                        1,
                        nbt.apply(
                                "{id:\"minecraft:mob_spawner\",Delay:20s,MinSpawnDelay:200s,MaxSpawnDelay:800s,SpawnCount:4s}"));
        spawner.setMaxSpawnDelay(400);
        spawner.setSpawnCount(2);
        check(
                spawner.getMaxSpawnDelay() == 400 && spawner.getSpawnCount() == 2 && spawner.getMinSpawnDelay() == 200,
                "spawner timing");
        try {
            spawner.setMinSpawnDelay(500);
            check(false, "spawner rejects a minimum above the maximum");
        } catch (IllegalArgumentException e) {
            check(true, "spawner rejects a minimum above the maximum");
        }
        var chest = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:chest\",Items:[]}"));
        var barrel = VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:barrel\",Items:[]}"));
        var furnace = VTileKinds.of(
                world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:blast_furnace\",cooking_total_time:100s}"));
        check(
                chest instanceof org.bukkit.block.Chest
                        && barrel instanceof org.bukkit.block.Barrel
                        && furnace instanceof org.bukkit.block.BlastFurnace f
                        && f.getCookTimeTotal() == 100,
                "container states");
        // The inventories' types need the server's registries (InventoryType names menu types): their
        // classes are generated here, with each kind's slots.
        check(
                org.bukkit.inventory.FurnaceInventory.class.isAssignableFrom(
                                Impl.of(VBlockInventory.class, InventorySlots.Furnace.class))
                        && org.bukkit.inventory.BrewerInventory.class.isAssignableFrom(
                                Impl.of(VBlockInventory.class, InventorySlots.Brewer.class))
                        && org.bukkit.inventory.DoubleChestInventory.class.isAssignableFrom(
                                Impl.of(VContainerState.VDoubleChest.class))
                        && org.bukkit.inventory.CraftingInventory.class.isAssignableFrom(
                                Impl.of(VMenuInventory.class, InventorySlots.Crafting.class)),
                "block and menu inventory classes");
        check(
                org.bukkit.inventory.view.AnvilView.class.isAssignableFrom(Impl.of(VMenuViews.Anvil.class))
                        && org.bukkit.inventory.view.EnchantmentView.class.isAssignableFrom(
                                Impl.of(VMenuViews.Enchanting.class))
                        && org.bukkit.inventory.view.MerchantView.class.isAssignableFrom(
                                Impl.of(VMenuViews.Merchants.class))
                        && org.bukkit.inventory.CraftingInventory.class.isAssignableFrom(
                                Impl.of(VMenuViews.PreparedCrafting.class))
                        && VMenuViews.resultSlot(org.bukkit.event.inventory.InventoryType.SMITHING) == 3,
                "typed menu views (#581)");
        var hopper = (org.bukkit.block.Hopper)
                VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:hopper\",TransferCooldown:3}"));
        hopper.setLock("key");
        check(
                hopper.getTransferCooldown() == 3
                        && hopper.isLocked()
                        && hopper.getLock().equals("key"),
                "hopper cooldown and lock");
        var structure = (org.bukkit.block.Structure)
                VTileKinds.of(
                        world,
                        0,
                        64,
                        0,
                        1,
                        nbt.apply(
                                "{id:\"minecraft:structure_block\",name:\"a:b\",sizeX:3,sizeY:4,sizeZ:5,mode:\"SAVE\",integrity:0.5f}"));
        check(
                structure.getStructureName().equals("a:b")
                        && structure.getStructureSize().getBlockY() == 4
                        && structure.getUsageMode() == org.bukkit.block.structure.UsageMode.SAVE
                        && structure.getIntegrity() == 0.5f,
                "structure block state");
        var campfire = (org.bukkit.block.Campfire) VTileKinds.of(
                world,
                0,
                64,
                0,
                1,
                nbt.apply("{id:\"minecraft:campfire\",CookingTimes:[I;1,2,3,4],CookingTotalTimes:[I;5,6,7,8]}"));
        campfire.setCookTime(0, 9);
        check(
                campfire.getCookTime(0) == 9 && campfire.getCookTime(3) == 4 && campfire.getCookTimeTotal(1) == 6,
                "campfire cooking times");
        var command = (org.bukkit.block.CommandBlock) VTileKinds.of(
                world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:command_block\",Command:\"say hi\",SuccessCount:2}"));
        check(
                command.getCommand().equals("say hi")
                        && command.getName().equals("@")
                        && command.getSuccessCount() == 2,
                "command block state");
        check(
                VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:ender_chest\"}"))
                                instanceof org.bukkit.block.EnderChest
                        && !(VTileKinds.of(world, 0, 64, 0, 1, nbt.apply("{id:\"minecraft:unknown\"}"))
                                instanceof org.bukkit.block.Container),
                "other block entities");
    }

    /** Vaults, trial spawners and conduits over their block entity data (#529). */
    private static void trialBlocks() throws Throwable {
        VWorld world = (VWorld) VWorld.NEW.invokeExact(0, "minecraft:overworld");
        var vault = (org.bukkit.block.Vault) VTileKinds.of(
                world,
                0,
                64,
                0,
                1,
                Snbt.compound(
                        "{id:\"minecraft:vault\",config:{activation_range:3.0d,deactivation_range:5.0d,loot_table:\"minecraft:a\"},"
                            + "server_data:{rewarded_players:[[I;1,2,3,4]],state_updating_resumes_at:7L}}"));
        java.util.UUID alex = new java.util.UUID(5, 6);
        check(
                vault.getActivationRange() == 3
                        && vault.getDeactivationRange() == 5
                        && vault.getNextStateUpdateTime() == 7
                        && vault.hasRewardedPlayer(new java.util.UUID(1L << 32 | 2, 3L << 32 | 4)),
                "vault config and server data");
        check(
                vault.addRewardedPlayer(alex)
                        && !vault.addRewardedPlayer(alex)
                        && vault.getRewardedPlayers().size() == 2
                        && vault.removeRewardedPlayer(alex)
                        && !vault.hasRewardedPlayer(alex),
                "vault rewarded players");
        vault.setDeactivationRange(6);
        try {
            vault.setActivationRange(7);
            check(false, "vault activation range above the deactivation range throws");
        } catch (IllegalArgumentException e) {
            check(vault.getActivationRange() == 3 && vault.getDeactivationRange() == 6, "vault ranges stay ordered");
        }
        var plain =
                (org.bukkit.block.Vault) VTileKinds.of(world, 0, 64, 0, 1, Snbt.compound("{id:\"minecraft:vault\"}"));
        check(
                plain.getActivationRange() == 4
                        && plain.getDeactivationRange() == 4.5
                        && plain.getConnectedPlayers().isEmpty(),
                "vault without config has Vanilla's default");
        var copy = vault.copy();
        check(
                copy instanceof org.bukkit.block.Vault v
                        && v.getDeactivationRange() == 6
                        && !copy.isPlaced()
                        && !copy.update(true),
                "a copied state is unplaced");
        var spawner = (org.bukkit.block.TrialSpawner)
                VTileKinds.of(
                        world,
                        0,
                        64,
                        0,
                        1,
                        Snbt.compound(
                                "{id:\"minecraft:trial_spawner\",normal_config:{total_mobs:10.0f,ticks_between_spawn:20},cooldown_ends_at:5L}"));
        var normal = spawner.getNormalConfiguration();
        normal.setBaseSimultaneousEntities(3);
        check(
                spawner.getCooldownEnd() == 5
                        && spawner.getRequiredPlayerRange() == 14
                        && spawner.getCooldownLength() == 36000
                        && normal.getBaseSpawnsBeforeCooldown() == 10
                        && normal.getBaseSimultaneousEntities() == 3
                        && normal.getAdditionalSimultaneousEntities() == 1
                        && normal.getDelay() == 20,
                "trial spawner timing and inline configuration");
        var conduit = (org.bukkit.block.Conduit)
                VTileKinds.of(world, 0, 64, 0, 1, Snbt.compound("{id:\"minecraft:conduit\"}"));
        check(
                !conduit.setTarget(null)
                        && conduit.getHuntingArea().getMinY() == 56
                        && conduit.getHuntingArea().getMaxX() == 9,
                "conduit target and hunting area");
        check(
                VTrialBlocks.nbtOf(com.google.gson.JsonParser.parseString("{\"a\":1,\"b\":1.5,\"c\":[2.0]}"))
                        .equals(java.util.Map.of("a", 1, "b", 1.5, "c", java.util.List.of(2.0))),
                "data pack JSON as NBT");
    }

    /**
     * The events protection plugins rely on (#652): hanging, entity placing, armour stand,
     * bucket, sign and lingering potion actions, item drops; the pre-login events come with
     * their own native kind where the server has it, and a refusal there ends the login.
     */
    private static void protectionEvents() {
        int action = org.openbukkit.abi.SoulEvents.event.GAMEPLAY_ACTION;
        java.util.Map<Class<?>, Integer> expected = java.util.Map.ofEntries(
                java.util.Map.entry(org.bukkit.event.hanging.HangingPlaceEvent.class, action),
                java.util.Map.entry(org.bukkit.event.hanging.HangingBreakEvent.class, action),
                java.util.Map.entry(org.bukkit.event.hanging.HangingBreakByEntityEvent.class, action),
                java.util.Map.entry(org.bukkit.event.entity.EntityPlaceEvent.class, action),
                java.util.Map.entry(org.bukkit.event.player.PlayerArmorStandManipulateEvent.class, action),
                java.util.Map.entry(org.bukkit.event.player.PlayerBucketEntityEvent.class, action),
                java.util.Map.entry(io.papermc.paper.event.player.PlayerOpenSignEvent.class, action),
                java.util.Map.entry(org.bukkit.event.entity.LingeringPotionSplashEvent.class, action),
                java.util.Map.entry(
                        org.bukkit.event.player.PlayerDropItemEvent.class,
                        org.openbukkit.abi.SoulEvents.event.PLAYER_DROP_ITEM),
                java.util.Map.entry(org.bukkit.event.player.AsyncPlayerPreLoginEvent.class, PreLogin.KIND),
                java.util.Map.entry(org.bukkit.event.player.PlayerPreLoginEvent.class, PreLogin.KIND));
        boolean all = true;
        for (var e : expected.entrySet()) {
            all &= e.getValue().equals(Events.KINDS.get(e.getKey().getName().replace('.', '/')));
        }
        check(all, "protection event classes map to their native events");
        check(
                PreLogin.refusal(java.util.UUID.randomUUID(), "Steve", "127.0.0.1", "") == null,
                "a pre-login nobody refuses goes on");
        var plugin = (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, m, a) -> switch (m.getName()) {
                    case "getName" -> "Test";
                    case "isEnabled" -> true;
                    default -> null;
                });
        var listener = new org.bukkit.event.Listener() {};
        var handlers = org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList();
        var banned = new org.bukkit.plugin.RegisteredListener(
                listener,
                (l, event) -> ((org.bukkit.event.player.AsyncPlayerPreLoginEvent) event)
                        .disallow(
                                org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                                net.kyori.adventure.text.Component.text("banned")),
                org.bukkit.event.EventPriority.NORMAL,
                plugin,
                false);
        handlers.register(banned);
        try {
            check(
                    net.kyori.adventure.text.Component.text("banned")
                            .equals(PreLogin.refusal(java.util.UUID.randomUUID(), "Steve", "127.0.0.1", "")),
                    "a pre-login refusal and its message");
        } finally {
            handlers.unregister(banned);
        }
    }

    /**
     * The vehicle, menu, crafting and container events (#581): each class maps to its kind, and a
     * class whose handler list its subclasses share gets their kinds too.
     */
    private static void menuEventKinds() {
        java.util.Map<Class<?>, Integer> expected = java.util.Map.ofEntries(
                java.util.Map.entry(
                        org.bukkit.event.vehicle.VehicleMoveEvent.class,
                        org.openbukkit.abi.SoulEvents.event.VEHICLE_MOVE),
                java.util.Map.entry(
                        org.bukkit.event.vehicle.VehicleCollisionEvent.class,
                        org.openbukkit.abi.SoulEvents.event.VEHICLE_ENTITY_COLLISION),
                java.util.Map.entry(
                        org.bukkit.event.inventory.PrepareInventoryResultEvent.class,
                        org.openbukkit.abi.SoulEvents.event.PREPARE_RESULT),
                java.util.Map.entry(
                        org.bukkit.event.inventory.PrepareAnvilEvent.class,
                        org.openbukkit.abi.SoulEvents.event.ANVIL_PREPARE),
                java.util.Map.entry(
                        org.bukkit.event.enchantment.PrepareItemEnchantEvent.class,
                        org.openbukkit.abi.SoulEvents.event.ENCHANT_PREPARE),
                java.util.Map.entry(
                        org.bukkit.event.inventory.SmithItemEvent.class,
                        org.openbukkit.abi.SoulEvents.event.INVENTORY_CLICK),
                java.util.Map.entry(
                        org.bukkit.event.block.BlockCookEvent.class, org.openbukkit.abi.SoulEvents.event.CAMPFIRE_COOK),
                java.util.Map.entry(
                        io.papermc.paper.event.player.PlayerPurchaseEvent.class,
                        org.openbukkit.abi.SoulEvents.event.PLAYER_TRADE),
                java.util.Map.entry(
                        io.papermc.paper.event.inventory.ItemCraftedEvent.class,
                        org.openbukkit.abi.SoulEvents.event.CRAFT_ITEM),
                java.util.Map.entry(
                        com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent.class,
                        org.openbukkit.abi.SoulEvents.event.PLAYER_RECIPE_BOOK_CLICK),
                java.util.Map.entry(
                        io.papermc.paper.event.player.PlayerLecternPageChangeEvent.class,
                        org.openbukkit.abi.SoulEvents.event.LECTERN_PAGE));
        boolean all = true;
        for (var e : expected.entrySet()) {
            all &= e.getValue().equals(Events.KINDS.get(e.getKey().getName().replace('.', '/')));
        }
        check(all, "vehicle, menu and container event classes map to their native events");
        java.util.Set<Integer> kinds = new java.util.HashSet<>(java.util.Set.of(
                org.openbukkit.abi.SoulEvents.event.PREPARE_RESULT,
                org.openbukkit.abi.SoulEvents.event.CAMPFIRE_COOK,
                org.openbukkit.abi.SoulEvents.event.BREWING_START));
        WorldEvents.implied(kinds);
        check(
                kinds.contains(org.openbukkit.abi.SoulEvents.event.ANVIL_PREPARE)
                        && kinds.contains(org.openbukkit.abi.SoulEvents.event.FURNACE_SMELT)
                        && kinds.contains(org.openbukkit.abi.SoulEvents.event.FURNACE_START_SMELT)
                        && kinds.contains(org.openbukkit.abi.SoulEvents.event.INVENTORY_OPEN)
                        && kinds.contains(org.openbukkit.abi.SoulEvents.event.CRAFT_ITEM)
                        && !kinds.contains(org.openbukkit.abi.SoulEvents.event.VEHICLE_MOVE),
                "shared handler lists imply their kinds");
    }

    /** The native events the layer delivers as Bukkit events (#529): each class maps to its kind. */
    private static void eventKinds() {
        java.util.Map<Class<?>, Integer> expected = java.util.Map.of(
                org.bukkit.event.player.PlayerToggleSneakEvent.class,
                        org.openbukkit.abi.SoulEvents.event.PLAYER_TOGGLE_SNEAK,
                org.bukkit.event.player.PlayerBedEnterEvent.class, org.openbukkit.abi.SoulEvents.event.PLAYER_BED_ENTER,
                org.bukkit.event.entity.ProjectileHitEvent.class, org.openbukkit.abi.SoulEvents.event.PROJECTILE_HIT,
                org.bukkit.event.vehicle.VehicleEnterEvent.class, org.openbukkit.abi.SoulEvents.event.VEHICLE_ENTER,
                org.bukkit.event.block.BlockGrowEvent.class, org.openbukkit.abi.SoulEvents.event.BLOCK_GROW,
                org.bukkit.event.world.ChunkLoadEvent.class, org.openbukkit.abi.SoulEvents.event.CHUNK_LOAD,
                org.bukkit.event.weather.ThunderChangeEvent.class, org.openbukkit.abi.SoulEvents.event.WEATHER_CHANGE,
                org.bukkit.event.inventory.FurnaceSmeltEvent.class, org.openbukkit.abi.SoulEvents.event.FURNACE_SMELT,
                org.bukkit.event.inventory.CraftItemEvent.class, org.openbukkit.abi.SoulEvents.event.CRAFT_ITEM,
                org.bukkit.event.block.BlockPlaceEvent.class, org.openbukkit.abi.SoulEvents.event.BLOCK_PLACE);
        boolean all = true;
        for (var e : expected.entrySet()) {
            all &= e.getValue().equals(Events.KINDS.get(e.getKey().getName().replace('.', '/')));
        }
        check(all, "Bukkit event classes map to their native events");
        menuEventKinds();
        protectionEvents();
        VStatistics.Parsed jump = VStatistics.parse("minecraft.custom:minecraft.jump");
        VStatistics.Parsed mined = VStatistics.parse("minecraft.mined:minecraft.stone");
        check(
                jump != null
                        && jump.statistic() == org.bukkit.Statistic.JUMP
                        && mined != null
                        && mined.statistic() == org.bukkit.Statistic.MINE_BLOCK
                        && mined.material() == org.bukkit.Material.STONE
                        && VStatistics.parse("minecraft:nothing") == null,
                "statistics by their ids");
        check(
                BlockEvents.tree(org.bukkit.Material.SPRUCE_SAPLING) == org.bukkit.TreeType.REDWOOD
                        && BlockEvents.tree(org.bukkit.Material.OAK_SAPLING) == org.bukkit.TreeType.TREE
                        && BlockEvents.tree(org.bukkit.Material.CRIMSON_FUNGUS) == org.bukkit.TreeType.CRIMSON_FUNGUS,
                "tree types of saplings");
        check(
                PlayerEvents.gameMode(3) == org.bukkit.GameMode.SPECTATOR
                        && PlayerEvents.gameMode(0) == org.bukkit.GameMode.SURVIVAL,
                "game modes by their ids");
    }

    /**
     * The parts of recipes, advancements and the main scoreboard over the ABI that need no server
     * (#529): records, number formats, display slots, requirements. Their calls need the server.
     */
    private static void abi2Areas() {
        var s = org.openbukkit.jvm.Native.scratch();
        var at = s.alloc(org.openbukkit.abi.SoulRecipes.RecipeIngredient.SIZE);
        VRecipes.ingredient(s, at, org.bukkit.inventory.RecipeChoice.empty());
        check(VRecipes.choice(at) == org.bukkit.inventory.RecipeChoice.empty(), "empty recipe ingredient as a record");
        var styled = io.papermc.paper.scoreboard.numbers.NumberFormat.styled(
                net.kyori.adventure.text.format.Style.style(net.kyori.adventure.text.format.NamedTextColor.RED));
        var fixed =
                io.papermc.paper.scoreboard.numbers.NumberFormat.fixed(net.kyori.adventure.text.Component.text("x"));
        java.util.function.Function<
                        io.papermc.paper.scoreboard.numbers.NumberFormat,
                        io.papermc.paper.scoreboard.numbers.NumberFormat>
                trip = f -> VMainObjectives.format(
                VMainObjectives.formatKind(f),
                VMainObjectives.formatValue(f) == null
                        ? ""
                        : net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson()
                                .serialize(VMainObjectives.formatValue(f)));
        check(
                trip.apply(styled).equals(styled)
                        && trip.apply(fixed).equals(fixed)
                        && trip.apply(io.papermc.paper.scoreboard.numbers.NumberFormat.blank())
                                .equals(io.papermc.paper.scoreboard.numbers.NumberFormat.blank())
                        && trip.apply(null) == null,
                "score number formats as the server's");
        boolean slots = true;
        for (org.bukkit.scoreboard.DisplaySlot d : org.bukkit.scoreboard.DisplaySlot.values()) {
            slots &= VMainObjectives.slot(VPluginScoreboard.slotId(d)) == d;
        }
        check(slots, "display slots as the server's ids");
        check(
                new VAdvancements.VRequirement(java.util.List.of("a")).isStrict()
                        && !new VAdvancements.VRequirement(java.util.List.of("a", "b")).isStrict(),
                "advancement requirements");
    }

    /** What the 0.1.15 plugin run found (#595): parts that need no world. */
    private static void pluginRun595() throws Exception {
        // A spawn deferred out of an event hook carries the UUID the plugin got at once.
        java.util.UUID id = new java.util.UUID(0x0000000100000002L, 0x0000000300000004L);
        check(
                VWorld.withUuid("", id).equals("{UUID:[I;1,2,3,4]}")
                        && VWorld.withUuid("{Item:{id:\"minecraft:stone\"}}", id)
                                .equals("{UUID:[I;1,2,3,4],Item:{id:\"minecraft:stone\"}}"),
                "World.spawn from an event hook: the data with the chosen UUID");
        // Paper's brigadier: CommandNode.removeCommand (Typewriter unregisters its commands).
        var node = com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("tw")
                .then(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("a"))
                .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<Object, Integer>argument(
                        "n", com.mojang.brigadier.arguments.IntegerArgumentType.integer()))
                .build();
        byte[] plainNode;
        try (InputStream in =
                SelfTest.class.getClassLoader().getResourceAsStream("com/mojang/brigadier/tree/CommandNode.class")) {
            plainNode = in.readAllBytes();
        }
        check(
                java.lang.classfile.ClassFile.of()
                        .parse(org.openbukkit.boot.LayerLoader.withRemoveCommand(plainNode))
                        .methods()
                        .stream()
                        .anyMatch(m -> m.methodName().equalsString("removeCommand")),
                "CommandNode declares removeCommand");
        if (node.getClass().getClassLoader() instanceof org.openbukkit.boot.LayerLoader) {
            java.lang.reflect.Method remove =
                    com.mojang.brigadier.tree.CommandNode.class.getMethod("removeCommand", String.class);
            remove.invoke(node, "a");
            remove.invoke(node, "n");
            check(
                    node.getChild("a") == null
                            && node.getChild("n") == null
                            && node.getChildren().isEmpty(),
                    "CommandNode.removeCommand");
        }
        // CraftCow.CraftVariant and the like are classes of their own: the name CraftCow is the
        // generated entity class's in NMS mode (MythicMobs' LinkageError).
        for (String name : new String[] {
            "CraftCat$CraftType",
            "CraftChicken$CraftVariant",
            "CraftCow$CraftVariant",
            "CraftFrog$CraftVariant",
            "CraftPig$CraftVariant",
            "CraftWolf$CraftVariant"
        }) {
            String outer = name.substring(0, name.indexOf('$'));
            check(
                    SelfTest.class.getClassLoader().getResource("org/bukkit/craftbukkit/entity/" + name + ".class")
                                    != null
                            && SelfTest.class
                                            .getClassLoader()
                                            .getResource("org/bukkit/craftbukkit/entity/" + outer + ".class")
                                    == null,
                    name + " without a class " + outer);
        }
        // Paper's feature flag provider is found (Worlds); its data comes from Mojang's registries.
        boolean provided;
        try {
            provided = org.bukkit.entity.EntityType.PIG.requiredFeatures().contains(org.bukkit.FeatureFlag.VANILLA);
        } catch (UnsupportedOperationException e) {
            provided = !NmsMode.running();
        }
        check(provided, "FeatureDependant.requiredFeatures through the provider");
        // EssentialsX 2.22 says "unsupported server version" for anything newer than 26.1.2.
        PluginDescriptionFile essentials = new PluginDescriptionFile("Essentials", "2.22.0-dev+1", "x.Main");
        check(
                "26.1.2".equals(PretendVersions.of(essentials, java.util.logging.Logger.getAnonymousLogger())),
                "EssentialsX 2.22 is told Minecraft 26.1.2");
    }

    /**
     * Paper's dialog API without a server (#551): Dialog.create through the service providers,
     * the SNBT definition the server gets, inputs of a custom click, layer callbacks.
     */
    private static void dialogs() {
        io.papermc.paper.dialog.Dialog dialog = io.papermc.paper.dialog.Dialog.create(b -> b.empty()
                .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(
                                net.kyori.adventure.text.Component.text("Settings"))
                        .body(java.util.List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                net.kyori.adventure.text.Component.text("Hello"))))
                        .inputs(java.util.List.of(
                                io.papermc.paper.registry.data.dialog.input.DialogInput.text(
                                                "name", net.kyori.adventure.text.Component.text("Name"))
                                        .maxLength(16)
                                        .build(),
                                io.papermc.paper.registry.data.dialog.input.DialogInput.bool(
                                                "sort", net.kyori.adventure.text.Component.text("Sort"))
                                        .initial(true)
                                        .build()))
                        .build())
                .type(io.papermc.paper.registry.data.dialog.type.DialogType.multiAction(java.util.List.of(
                                io.papermc.paper.registry.data.dialog.ActionButton.builder(
                                                net.kyori.adventure.text.Component.text("Save"))
                                        .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick(
                                                net.kyori.adventure.key.Key.key("test:save"),
                                                net.kyori.adventure.nbt.api.BinaryTagHolder.binaryTagHolder(
                                                        "{page:2}")))
                                        .build(),
                                io.papermc.paper.registry.data.dialog.ActionButton.builder(
                                                net.kyori.adventure.text.Component.text("Help"))
                                        .action(io.papermc.paper.registry.data.dialog.action.DialogAction.staticAction(
                                                net.kyori.adventure.text.event.ClickEvent.openUrl(
                                                        "https://example.org")))
                                        .build()))
                        .columns(1)
                        .build()));
        var def = (java.util.Map<?, ?>) Snbt.parse(VDialogs.spec(dialog));
        var actions = (java.util.List<?>) def.get("actions");
        var save = (java.util.Map<?, ?>) ((java.util.Map<?, ?>) actions.get(0)).get("action");
        var help = (java.util.Map<?, ?>) ((java.util.Map<?, ?>) actions.get(1)).get("action");
        var inputs = (java.util.List<?>) def.get("inputs");
        check(
                "minecraft:multi_action".equals(def.get("type"))
                        && ((Number) def.get("columns")).intValue() == 1
                        && "minecraft:dynamic/custom".equals(save.get("type"))
                        && "test:save".equals(save.get("id"))
                        && ((Number) ((java.util.Map<?, ?>) save.get("additions")).get("page")).intValue() == 2
                        && "minecraft:open_url".equals(help.get("type"))
                        && "https://example.org".equals(help.get("url"))
                        && "minecraft:text".equals(((java.util.Map<?, ?>) inputs.get(0)).get("type"))
                        && ((Number) ((java.util.Map<?, ?>) inputs.get(0)).get("max_length")).intValue() == 16
                        && "minecraft:plain_message"
                                .equals(((java.util.Map<?, ?>) ((java.util.List<?>) def.get("body")).get(0))
                                        .get("type"))
                        && "close".equals(def.get("after_action")),
                "dialog as Vanilla's SNBT definition");
        var view = new VDialogs.Response("{name:\"Steve\",sort:1b,amount:2.5f}");
        check(
                "Steve".equals(view.getText("name"))
                        && Boolean.TRUE.equals(view.getBoolean("sort"))
                        && view.getFloat("amount") == 2.5f
                        && view.getText("none") == null,
                "dialog response view");
        String[] got = new String[1];
        var callback = io.papermc.paper.registry.data.dialog.action.DialogAction.customClick(
                (r, a) -> got[0] = r.getText("name"),
                net.kyori.adventure.text.event.ClickCallback.Options.builder()
                        .uses(1)
                        .build());
        String id = callback.id().asString();
        boolean ran = VDialogs.runCallback(id, "{name:\"Alex\"}", net.kyori.adventure.audience.Audience.empty());
        got[0] = "Alex".equals(got[0]) ? "first" : null;
        VDialogs.runCallback(id, "{name:\"Again\"}", net.kyori.adventure.audience.Audience.empty());
        check(
                ran
                        && "first".equals(got[0])
                        && !VDialogs.runCallback("test:save", "", net.kyori.adventure.audience.Audience.empty()),
                "dialog callbacks: run once, other ids are no callbacks");
        check(
                new VDialogs.Notice(null).action().width() == 150
                        && VDialogs.spec(io.papermc.paper.dialog.Dialog.create(b -> b.empty()
                                        .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(
                                                        net.kyori.adventure.text.Component.text("x"))
                                                .build())
                                        .type(io.papermc.paper.registry.data.dialog.type.DialogType.notice())))
                                .contains("minecraft:notice"),
                "notice dialog with Vanilla's default button");
    }

    /** Item metas of the kinds over item components (#529). */
    private static void itemMetas() {
        var book = (org.bukkit.inventory.meta.BookMeta) VItemMeta.create(org.bukkit.Material.WRITTEN_BOOK);
        book.setTitle("Story");
        book.setAuthor("Alex");
        book.addPages(net.kyori.adventure.text.Component.text("one"), net.kyori.adventure.text.Component.text("two"));
        book.setGeneration(org.bukkit.inventory.meta.BookMeta.Generation.COPY_OF_COPY);
        var copy = book.clone();
        check(
                copy.getTitle().equals("Story")
                        && copy.getAuthor().equals("Alex")
                        && copy.getPageCount() == 2
                        && copy.getPage(2).equals("two")
                        && copy.getGeneration() == org.bukkit.inventory.meta.BookMeta.Generation.COPY_OF_COPY
                        && copy.equals(book),
                "written book meta");
        var writable = (org.bukkit.inventory.meta.WritableBookMeta) VItemMeta.create(org.bukkit.Material.WRITABLE_BOOK);
        writable.addPage("draft");
        check(
                writable.getPages().equals(java.util.List.of("draft"))
                        && !((org.bukkit.inventory.meta.BookMeta) writable).hasTitle(),
                "writable book meta");
        var bottle = (org.bukkit.inventory.meta.OminousBottleMeta) VItemMeta.create(org.bukkit.Material.OMINOUS_BOTTLE);
        bottle.setAmplifier(3);
        var stand = (com.destroystokyo.paper.inventory.meta.ArmorStandMeta)
                VItemMeta.create(org.bukkit.Material.ARMOR_STAND);
        stand.setSmall(true);
        var map = (org.bukkit.inventory.meta.MapMeta) VItemMeta.create(org.bukkit.Material.FILLED_MAP);
        map.setMapId(7);
        map.setScaling(true);
        var recipes =
                (org.bukkit.inventory.meta.KnowledgeBookMeta) VItemMeta.create(org.bukkit.Material.KNOWLEDGE_BOOK);
        recipes.addRecipe(org.bukkit.NamespacedKey.minecraft("stick"));
        var axolotl =
                (org.bukkit.inventory.meta.AxolotlBucketMeta) VItemMeta.create(org.bukkit.Material.AXOLOTL_BUCKET);
        axolotl.setVariant(org.bukkit.entity.Axolotl.Variant.BLUE);
        check(
                bottle.getAmplifier() == 3
                        && stand.isSmall()
                        && !stand.isMarker()
                        && map.getMapId() == 7
                        && map.isScaling()
                        && recipes.getRecipes().equals(java.util.List.of(org.bukkit.NamespacedKey.minecraft("stick")))
                        && axolotl.getVariant() == org.bukkit.entity.Axolotl.Variant.BLUE
                        && VItemMeta.create(org.bukkit.Material.SHIELD) instanceof org.bukkit.inventory.meta.ShieldMeta
                        && VItemMeta.create(org.bukkit.Material.SHIELD)
                                instanceof org.bukkit.inventory.meta.BlockStateMeta
                        && !(VItemMeta.create(org.bukkit.Material.WHITE_BANNER)
                                instanceof org.bukkit.inventory.meta.ShieldMeta),
                "item meta kinds over their components");
    }

    /** Armor trims, legacy potion data, Spigot's book pages, map views and mount inventories (#550). */
    private static void itemMetasMore() throws ReflectiveOperationException {
        var armor = (org.bukkit.inventory.meta.ArmorMeta)
                Impl.of(VMetaKinds.VArmorMeta.class).getDeclaredConstructor().newInstance();
        // Trim entries come from the server's registries, which this test has not: the component as read.
        ((VItemMeta) armor)
                .tags()
                .put(
                        "minecraft:trim",
                        new java.util.LinkedHashMap<>(
                                java.util.Map.of("material", "minecraft:gold", "pattern", "minecraft:coast")));
        var trim = ((VItemMeta) armor).toComponents().get("minecraft:trim");
        check(
                armor.hasTrim()
                        && trim instanceof java.util.Map<?, ?> t
                        && "minecraft:gold".equals(t.get("material"))
                        && "minecraft:coast".equals(t.get("pattern")),
                "armor trim component");
        armor.setTrim(null);
        check(!armor.hasTrim(), "armor trim removed");

        var potion = (org.bukkit.inventory.meta.PotionMeta) VItemMeta.create(org.bukkit.Material.POTION);
        potion.setBasePotionData(new org.bukkit.potion.PotionData(org.bukkit.potion.PotionType.SWIFTNESS, true, false));
        // Reading the potion back needs the server's registries: the component as written.
        check(
                String.valueOf(((VItemMeta) potion).toComponents().get("minecraft:potion_contents"))
                        .contains("minecraft:long_swiftness"),
                "legacy potion data writes the long_ potion");

        var book = (org.bukkit.inventory.meta.BookMeta) VItemMeta.create(org.bukkit.Material.WRITTEN_BOOK);
        book.spigot()
                .setPages(new net.md_5.bungee.api.chat.BaseComponent[] {new net.md_5.bungee.api.chat.TextComponent("hi")
                });
        book.spigot().addPage(new net.md_5.bungee.api.chat.BaseComponent[] {
            new net.md_5.bungee.api.chat.TextComponent("there")
        });
        check(
                book.getPageCount() == 2
                        && book.getPage(2).equals("there")
                        && net.md_5.bungee.api.chat.BaseComponent.toPlainText(
                                        book.spigot().getPage(1))
                                .equals("hi"),
                "Spigot's book pages");

        var map = (org.bukkit.inventory.meta.MapMeta) VItemMeta.create(org.bukkit.Material.FILLED_MAP);
        check(!map.hasMapView() && map.getMapView() == null, "map without a view");
        map.setMapView(VMapView.of(9));
        check(
                map.hasMapView()
                        && map.getMapId() == 9
                        && map.getMapView().getId() == 9
                        && !map.getMapView().isVirtual(),
                "map view by id");

        var egg = (org.bukkit.inventory.meta.SpawnEggMeta) VItemMeta.create(org.bukkit.Material.PIG_SPAWN_EGG);
        try {
            egg.getSpawnedType();
            check(false, "spawn egg type as Paper");
        } catch (UnsupportedOperationException e) {
            check(e.getMessage().contains("item type"), "spawn egg type as Paper");
        }
        check(!((org.bukkit.inventory.meta.BlockDataMeta) egg).hasBlockData(), "block data meta without block state");
        check(
                org.bukkit.inventory.LlamaInventory.class.isAssignableFrom(
                                Impl.of(VMountInventory.VLlamaInventory.class))
                        && org.bukkit.inventory.HorseInventory.class.isAssignableFrom(
                                Impl.of(VMountInventory.VHorseInventory.class)),
                "mount inventories");
    }

    /** Paper's data component values over Vanilla's components (#529): built, written and read back. */
    private static void dataComponents() {
        Impl.of(io.papermc.paper.datacomponent.item.OpenBukkitItemComponents.class);
        var food = io.papermc.paper.datacomponent.item.FoodProperties.food()
                .nutrition(4)
                .saturation(2.5f)
                .canAlwaysEat(true)
                .build();
        check(
                VMoreComponents.read(
                                        io.papermc.paper.datacomponent.item.FoodProperties.class,
                                        VMoreComponents.write(food))
                                .equals(food)
                        && food.toBuilder().nutrition(6).build().nutrition() == 6,
                "food component");
        var book = io.papermc.paper.datacomponent.item.WrittenBookContent.writtenBookContent("Title", "Alex")
                .addPage(net.kyori.adventure.text.Component.text("page"))
                .generation(1)
                .build();
        var back = (io.papermc.paper.datacomponent.item.WrittenBookContent) VMoreComponents.read(
                io.papermc.paper.datacomponent.item.WrittenBookContent.class, VMoreComponents.write(book));
        check(
                back.title().raw().equals("Title")
                        && back.author().equals("Alex")
                        && back.generation() == 1
                        && back.pages().getFirst().raw().equals(net.kyori.adventure.text.Component.text("page")),
                "written book component");
        var equip = io.papermc.paper.datacomponent.item.Equippable.equippable(org.bukkit.inventory.EquipmentSlot.HEAD)
                .assetId(net.kyori.adventure.key.Key.key("test:hat"))
                .build();
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> nbt = (java.util.Map<String, Object>) VMoreComponents.write(equip);
        check(
                nbt.get("slot").equals("head")
                        && nbt.get("asset_id").equals("test:hat")
                        && Boolean.TRUE.equals(nbt.get("swappable"))
                        && VMoreComponents.read(io.papermc.paper.datacomponent.item.Equippable.class, nbt)
                                .equals(equip),
                "equippable component");
        var weapon = io.papermc.paper.datacomponent.item.Weapon.weapon()
                .itemDamagePerAttack(2)
                .build();
        var cooldown = io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(1.5f)
                .build();
        check(
                VMoreComponents.read(io.papermc.paper.datacomponent.item.Weapon.class, VMoreComponents.write(weapon))
                                .equals(weapon)
                        && VMoreComponents.read(
                                        io.papermc.paper.datacomponent.item.UseCooldown.class,
                                        VMoreComponents.write(cooldown))
                                .equals(cooldown),
                "weapon and cooldown components");
    }

    /** Paper's components for using items (#529): built through the bridges, written as Vanilla's and read back. */
    private static void useComponents() {
        Impl.of(io.papermc.paper.datacomponent.item.OpenBukkitItemComponents.class);
        java.util.function.BiFunction<Class<?>, Object, Object> round =
                (c, v) -> VUseComponents.read(c, Snbt.parse(Snbt.write(VUseComponents.write(v))));
        var block = io.papermc.paper.registry.TypedKey.create(
                io.papermc.paper.registry.RegistryKey.BLOCK, net.kyori.adventure.key.Key.key("stone"));
        var tag = io.papermc.paper.registry.tag.TagKey.create(
                io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE, "is_fire");
        var fire = new VUseComponents.TagSet<>(tag);
        var tool = io.papermc.paper.datacomponent.item.Tool.tool()
                .damagePerBlock(2)
                .defaultMiningSpeed(1.5f)
                .addRule(io.papermc.paper.datacomponent.item.Tool.rule(
                        io.papermc.paper.registry.set.RegistrySet.keySet(
                                io.papermc.paper.registry.RegistryKey.BLOCK, block),
                        8f,
                        net.kyori.adventure.util.TriState.TRUE))
                .build();
        check(round.apply(io.papermc.paper.datacomponent.item.Tool.class, tool).equals(tool), "tool component");
        var consumable = io.papermc.paper.datacomponent.item.Consumable.consumable()
                .consumeSeconds(0.8f)
                .animation(io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.DRINK)
                .addEffect(io.papermc.paper.datacomponent.item.consumable.ConsumeEffect.teleportRandomlyEffect(8))
                .addEffect(io.papermc.paper.datacomponent.item.consumable.ConsumeEffect.clearAllStatusEffects())
                .addEffect(io.papermc.paper.datacomponent.item.consumable.ConsumeEffect.playSoundConsumeEffect(
                        net.kyori.adventure.key.Key.key("entity.cat.ambient")))
                .build();
        @SuppressWarnings("unchecked")
        var nbt = (java.util.Map<String, Object>) VUseComponents.write(consumable);
        check(
                "drink".equals(nbt.get("animation"))
                        && round.apply(io.papermc.paper.datacomponent.item.Consumable.class, consumable)
                                .equals(consumable)
                        && consumable.toBuilder().consumeSeconds(2).build().consumeSeconds() == 2,
                "consumable component");
        var death = io.papermc.paper.datacomponent.item.DeathProtection.deathProtection(java.util.List.of(
                io.papermc.paper.datacomponent.item.consumable.ConsumeEffect.clearAllStatusEffects()));
        check(
                round.apply(io.papermc.paper.datacomponent.item.DeathProtection.class, death)
                        .equals(death),
                "death protection component");
        var blocking = io.papermc.paper.datacomponent.item.BlocksAttacks.blocksAttacks()
                .blockDelaySeconds(0.25f)
                .addDamageReduction(io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction.damageReduction()
                        .base(1)
                        .factor(0.5f)
                        .build())
                .itemDamage(io.papermc.paper.datacomponent.item.blocksattacks.ItemDamageFunction.itemDamageFunction()
                        .threshold(3)
                        .base(1)
                        .factor(1)
                        .build())
                .bypassedBy(fire)
                .blockSound(net.kyori.adventure.key.Key.key("item.shield.block"))
                .build();
        @SuppressWarnings("unchecked")
        var blockingNbt = (java.util.Map<String, Object>) VUseComponents.write(blocking);
        check(
                "#minecraft:is_fire".equals(blockingNbt.get("bypassed_by"))
                        && round.apply(io.papermc.paper.datacomponent.item.BlocksAttacks.class, blocking)
                                .equals(blocking)
                        && blocking.itemDamage().damageToApply(2) == 0
                        && blocking.itemDamage().damageToApply(4.5f) == 5,
                "blocks attacks component");
        var kinetic = io.papermc.paper.datacomponent.item.KineticWeapon.kineticWeapon()
                .delayTicks(5)
                .damageConditions(io.papermc.paper.datacomponent.item.KineticWeapon.condition(20, 0.5f, 0.1f))
                .damageMultiplier(1.5f)
                .build();
        var piercing = io.papermc.paper.datacomponent.item.PiercingWeapon.piercingWeapon()
                .dismounts(true)
                .build();
        var range = io.papermc.paper.datacomponent.item.AttackRange.attackRange()
                .maxReach(4)
                .build();
        var swing = io.papermc.paper.datacomponent.item.SwingAnimation.swingAnimation()
                .type(io.papermc.paper.datacomponent.item.SwingAnimation.Animation.STAB)
                .duration(10)
                .build();
        var use = io.papermc.paper.datacomponent.item.UseEffects.useEffects()
                .canSprint(true)
                .speedMultiplier(0.5f)
                .build();
        check(
                round.apply(io.papermc.paper.datacomponent.item.KineticWeapon.class, kinetic)
                                .equals(kinetic)
                        && round.apply(io.papermc.paper.datacomponent.item.PiercingWeapon.class, piercing)
                                .equals(piercing)
                        && round.apply(io.papermc.paper.datacomponent.item.AttackRange.class, range)
                                .equals(range)
                        && round.apply(io.papermc.paper.datacomponent.item.SwingAnimation.class, swing)
                                .equals(swing)
                        && round.apply(io.papermc.paper.datacomponent.item.UseEffects.class, use)
                                .equals(use),
                "weapon components");
        var resistant = io.papermc.paper.datacomponent.item.DamageResistant.damageResistant(fire);
        var enchantable = io.papermc.paper.datacomponent.item.Enchantable.enchantable(15);
        var visibility = io.papermc.paper.datacomponent.item.MobVisibility.mobVisibility(
                io.papermc.paper.registry.set.RegistrySet.keySet(
                        io.papermc.paper.registry.RegistryKey.ENTITY_TYPE,
                        io.papermc.paper.registry.TypedKey.create(
                                io.papermc.paper.registry.RegistryKey.ENTITY_TYPE,
                                net.kyori.adventure.key.Key.key("zombie"))),
                0.5f);
        check(
                round.apply(io.papermc.paper.datacomponent.item.DamageResistant.class, resistant)
                                .equals(resistant)
                        && round.apply(io.papermc.paper.datacomponent.item.Enchantable.class, enchantable)
                                .equals(enchantable)
                        && round.apply(io.papermc.paper.datacomponent.item.MobVisibility.class, visibility)
                                .equals(visibility)
                        && round.apply(
                                        io.papermc.paper.datacomponent.item.VillagerFood.class,
                                        io.papermc.paper.datacomponent.item.VillagerFood.villagerFood(4))
                                .equals(io.papermc.paper.datacomponent.item.VillagerFood.villagerFood(4))
                        && round.apply(
                                        io.papermc.paper.datacomponent.item.MapId.class,
                                        io.papermc.paper.datacomponent.item.MapId.mapId(7))
                                .equals(io.papermc.paper.datacomponent.item.MapId.mapId(7)),
                "number and set components");
        var sign = io.papermc.paper.datacomponent.item.SignText.signText()
                .line(1, net.kyori.adventure.text.Component.text("Hi"))
                .color(org.bukkit.DyeColor.RED)
                .hasGlowingText(true)
                .build();
        check(
                round.apply(io.papermc.paper.datacomponent.item.SignText.class, sign)
                                .equals(sign)
                        && sign.lines().get(1).equals(net.kyori.adventure.text.Component.text("Hi")),
                "sign text component");
        var predicate = io.papermc.paper.datacomponent.item.ItemAdventurePredicate.itemAdventurePredicate()
                .addPredicate(io.papermc.paper.block.BlockPredicate.predicate()
                        .blocks(io.papermc.paper.registry.set.RegistrySet.keySet(
                                io.papermc.paper.registry.RegistryKey.BLOCK, block))
                        .build())
                .build();
        var predicateBack = (io.papermc.paper.datacomponent.item.ItemAdventurePredicate)
                round.apply(io.papermc.paper.datacomponent.item.ItemAdventurePredicate.class, predicate);
        check(predicateBack.predicates().getFirst().blocks().contains(block), "adventure predicate component");
        var skin = io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile()
                .name("Alex")
                .skinPatch(p -> p.body(net.kyori.adventure.key.Key.key("entity/player/wide/alex"))
                        .model(org.bukkit.profile.PlayerTextures.SkinModel.SLIM))
                .build();
        var skinBack = (io.papermc.paper.datacomponent.item.ResolvableProfile) VComponents.read(
                "minecraft:profile", Snbt.parse(Snbt.write(VComponents.write("minecraft:profile", skin))));
        check(
                skinBack.skinPatch().model() == org.bukkit.profile.PlayerTextures.SkinModel.SLIM
                        && skinBack.skinPatch().body().asString().equals("minecraft:entity/player/wide/alex"),
                "profile skin patch");
        var byName = VProfile.create(null, "ProfileTest");
        check(
                byName.completeFromCache(false, false)
                        && byName.getId()
                                .equals(java.util.UUID.nameUUIDFromBytes(
                                        "OfflinePlayer:ProfileTest".getBytes(java.nio.charset.StandardCharsets.UTF_8))),
                "profile completes from the cache (offline UUID)");
        check(
                io.papermc.paper.datacomponent.item.attribute.AttributeModifierDisplay.hidden()
                        == VUseComponents.Display.HIDDEN,
                "attribute modifier display bridge");
    }

    /**
     * Entity, living entity and player members of #529 that need no server: brain memories and
     * entity data as Vanilla saves them, and a player's input keys.
     */
    private static void entityMore(VWorld world) {
        VPlayer distant = VPlayer.create(world, UUID.randomUUID(), "Distant");
        int view = VEntityTraits.PLAYER_VIEW_DISTANCE;
        check(
                VEntityTraits.distance(distant, view, org.openbukkit.abi.SoulCore.status.WRONG_PHASE, 0) == null
                        && VEntityTraits.distance(distant, view, org.openbukkit.abi.SoulCore.status.OK, 12) == 12
                        && VEntityTraits.distance(distant, view, org.openbukkit.abi.SoulCore.status.WRONG_PHASE, 0)
                                == 12
                        && VEntityTraits.distance(
                                        distant,
                                        VEntityTraits.PLAYER_SIMULATION_DISTANCE,
                                        org.openbukkit.abi.SoulCore.status.WRONG_PHASE,
                                        0)
                                == null
                        && VEntityTraits.distance(distant, view, org.openbukkit.abi.SoulCore.status.NOT_FOUND, 0)
                                == null,
                "a player's view distance read on a network thread is the last read (BetterView)");
        // #588: an entity created outside the world keeps its data in the layer until it is added.
        var created = world.createEntity(new org.bukkit.Location(world, 1, 2, 3), org.bukkit.entity.Zombie.class);
        check(
                !created.isInWorld()
                        && !created.isValid()
                        && created.getOrigin() == null
                        && created.getEntitySpawnReason()
                                == org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT
                        && java.util.List.of(1.0, 2.0, 3.0)
                                .equals(VEntityKinds.nbt(created).get("Pos")),
                "createEntity: outside the world, its data in the layer: " + VEntityKinds.nbt(created));
        UUID id = UUID.randomUUID();
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        VEntityKinds.DETACHED.put(id, data);
        try {
            var villager =
                    (org.bukkit.entity.Villager) VEntity.create(world, id, org.bukkit.entity.EntityType.VILLAGER);
            villager.setMemory(org.bukkit.entity.memory.MemoryKey.LAST_SLEPT, 1200L);
            villager.setMemory(org.bukkit.entity.memory.MemoryKey.GOLEM_DETECTED_RECENTLY, true);
            check(
                    Snbt.write(data)
                                    .equals("{Brain:{memories:{\"minecraft:last_slept\":{value:1200L},"
                                            + "\"minecraft:golem_detected_recently\":{value:1b}}}}")
                            && villager.getMemory(org.bukkit.entity.memory.MemoryKey.LAST_SLEPT) == 1200L
                            && villager.getMemory(org.bukkit.entity.memory.MemoryKey.GOLEM_DETECTED_RECENTLY)
                            && villager.getMemory(org.bukkit.entity.memory.MemoryKey.HOME) == null,
                    "brain memories as Vanilla saves them: " + Snbt.write(data));
            villager.setNoDamageTicks(7);
            villager.setInvulnerableTime(3);
            check(
                    villager.getNoDamageTicks() == 7 && villager.getInvulnerableTime() == 3,
                    "no damage ticks apart from the invulnerable time, as Paper");
            check(
                    villager.getAsString().startsWith("{Brain:")
                            && villager.getAsString().contains(",id:\"minecraft:villager\",")
                            && !villager.getAsString().contains("UUID")
                            && villager.createSnapshot().getEntityType() == org.bukkit.entity.EntityType.VILLAGER,
                    "entity as a summon string (sorted keys, as Paper): " + villager.getAsString());
        } finally {
            VEntityKinds.DETACHED.remove(id);
        }
        var zombie = (org.bukkit.entity.Zombie)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ZOMBIE);
        var pathfinder = zombie.getPathfinder();
        check(
                pathfinder.getEntity() == zombie
                        && pathfinder.findPath(new org.bukkit.Location(world, 0, 64, 0)) == null
                        && Layer.server.getMobGoals() == VMobGoals.INSTANCE,
                "mob pathfinder and mob goals (off a callback: no path)");
        var input = new VPlayerMore.Input(
                org.openbukkit.abi.SoulPlayers.input_key.FORWARD | org.openbukkit.abi.SoulPlayers.input_key.SHIFT);
        check(input.isForward() && input.isSneak() && !input.isJump() && !input.isBackward(), "player input keys");
    }

    /**
     * API calls that threw on Soulshale where Paper answers (#683) and the player inventory's
     * body and saddle slots (#685), as far as they need no server.
     */
    private static void unsupported683(VWorld world) {
        Player player = VPlayer.create(world, UUID.randomUUID(), "Steve");
        check(player.getInventory().getSize() == 43, "player inventory has Paper's 43 slots (body 41, saddle 42)");
        var zombie = (org.bukkit.entity.Zombie)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ZOMBIE);
        var pig = VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.PIG);
        var item = VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ITEM);
        var bolt = VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.LIGHTNING_BOLT);
        check(
                zombie.soundSource() == net.kyori.adventure.sound.Sound.Source.HOSTILE
                        && pig.soundSource() == net.kyori.adventure.sound.Sound.Source.NEUTRAL
                        && item.soundSource() == net.kyori.adventure.sound.Sound.Source.AMBIENT
                        && bolt.soundSource() == net.kyori.adventure.sound.Sound.Source.WEATHER
                        && player.soundSource() == net.kyori.adventure.sound.Sound.Source.PLAYER,
                "entity sound sources");
        check(
                !zombie.canBreed()
                        && !zombie.getAgeLock()
                        && zombie.getVillagerProfession() == null
                        && item.getWeapon() == null,
                "zombie Ageable members and a non-living entity's weapon");
        UUID id = UUID.randomUUID();
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("DeathLootTable", "minecraft:entities/pig");
        VEntityKinds.DETACHED.put(id, data);
        try {
            var cow = (org.bukkit.entity.Cow) VEntity.create(world, id, org.bukkit.entity.EntityType.COW);
            cow.setSeed(9L);
            cow.setLootTable(null);
            check(
                    cow.getSeed() == 9L && Byte.valueOf((byte) 0).equals(data.get("DeathLootTable")),
                    "mob loot table seed, cleared table as Vanilla reads none: " + data);
        } finally {
            VEntityKinds.DETACHED.remove(id);
        }
        var links = (VServerLinks) Layer.server.getServerLinks();
        var bug = links.addLink(org.bukkit.ServerLinks.Type.REPORT_BUG, java.net.URI.create("https://example.org/bug"));
        links.setLink(org.bukkit.ServerLinks.Type.REPORT_BUG, java.net.URI.create("https://example.org/bugs"));
        var own = links.addLink(
                net.kyori.adventure.text.Component.text("Map"), java.net.URI.create("https://example.org/map"));
        check(
                links.getLinks().size() == 2
                        && !links.removeLink(bug)
                        && links.copy().getLinks().size() == 2
                        && links.getLink(org.bukkit.ServerLinks.Type.REPORT_BUG)
                                .getUrl()
                                .toString()
                                .endsWith("/bugs")
                        && links.removeLink(own)
                        && links.removeLink(links.getLink(org.bukkit.ServerLinks.Type.REPORT_BUG))
                        && links.getLinks().isEmpty(),
                "server links");
        var meta = VItemMeta.create(org.bukkit.Material.WRITTEN_BOOK);
        meta.setCanDestroy(java.util.EnumSet.of(org.bukkit.Material.STONE));
        boolean stone = meta.getCanDestroy().equals(java.util.Set.of(org.bukkit.Material.STONE))
                && meta.getDestroyableKeys().equals(java.util.Set.of(org.bukkit.NamespacedKey.minecraft("stone")))
                && meta.tags().get("minecraft:can_break") instanceof java.util.Map<?, ?> m
                && "minecraft:stone".equals(m.get("blocks"));
        meta.setPlaceableKeys(java.util.List.of(new com.destroystokyo.paper.NamespacedTag("minecraft", "logs")));
        meta.setCanDestroy(java.util.Set.of());
        check(
                stone
                        && meta.hasPlaceableKeys()
                        && meta.getCanPlaceOn().isEmpty()
                        && !meta.hasDestroyableKeys()
                        && meta.tags().get("minecraft:can_place_on") instanceof java.util.Map<?, ?> p
                        && "#minecraft:logs".equals(p.get("blocks")),
                "adventure predicates as Bukkit's block lists");
        meta.setDamageResistantTypes(io.papermc.paper.registry.set.RegistrySet.keySet(
                io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE,
                io.papermc.paper.registry.TypedKey.create(
                        io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE,
                        net.kyori.adventure.key.Key.key("minecraft:fall"))));
        check(
                meta.getDamageResistantTypes().values().size() == 1
                        && meta.tags().get("minecraft:damage_resistant") instanceof java.util.Map<?, ?> d
                        && "minecraft:fall".equals(d.get("types")),
                "damage resistant types");
        var console = Layer.server.getConsoleSender();
        boolean opChange;
        try {
            console.setOp(false);
            opChange = true;
        } catch (UnsupportedOperationException e) {
            opChange = false;
        }
        check(
                console.hasPermission("any.node") && !console.isPermissionSet("any.node") && !opChange,
                "console permissions are an operator's PermissibleBase");
        var offline = Layer.server.getOfflinePlayer(UUID.randomUUID());
        boolean typed = false;
        boolean amount = false;
        try {
            offline.decrementStatistic(org.bukkit.Statistic.MINE_BLOCK);
        } catch (IllegalArgumentException e) {
            typed = true;
        }
        try {
            offline.incrementStatistic(org.bukkit.Statistic.JUMP, 0);
        } catch (IllegalArgumentException e) {
            amount = true;
        }
        check(typed && amount, "offline player statistics check their arguments as Paper");
    }

    /** Whether a call reaches the server's newer interface versions (here without a server: their check refuses). */
    private static boolean wired(Runnable call) {
        try {
            call.run();
            return false;
        } catch (UnsupportedOperationException e) {
            return e.getMessage() != null && e.getMessage().contains("needs a newer server");
        }
    }

    private static boolean refuses(Runnable call, Class<? extends RuntimeException> type) {
        try {
            call.run();
            return false;
        } catch (RuntimeException e) {
            return type.isInstance(e);
        }
    }

    /** The remaining Paper methods of #692: what the layer answers itself, and that the rest reaches the server. */
    @SuppressWarnings("deprecation")
    private static void unsupported692(VWorld world) throws java.io.IOException {
        Player player = VPlayer.create(world, UUID.randomUUID(), "Steve");
        Player other = VPlayer.create(world, UUID.randomUUID(), "Alex");
        var zombie = (org.bukkit.entity.Zombie)
                VEntity.create(world, UUID.randomUUID(), org.bukkit.entity.EntityType.ZOMBIE);
        // The deprecated item tag container is a view of the persistent data container.
        var meta = VItemMeta.create(org.bukkit.Material.WRITTEN_BOOK);
        var tags = meta.getCustomTagContainer();
        var key = new org.bukkit.NamespacedKey("test", "level");
        var nestedKey = new org.bukkit.NamespacedKey("test", "nested");
        tags.setCustomTag(key, org.bukkit.inventory.meta.tags.ItemTagType.INTEGER, 7);
        var nested = tags.getAdapterContext().newTagContainer();
        nested.setCustomTag(key, org.bukkit.inventory.meta.tags.ItemTagType.STRING, "x");
        tags.setCustomTag(nestedKey, org.bukkit.inventory.meta.tags.ItemTagType.TAG_CONTAINER, nested);
        var back = tags.getCustomTag(nestedKey, org.bukkit.inventory.meta.tags.ItemTagType.TAG_CONTAINER);
        check(
                Integer.valueOf(7)
                                .equals(meta.getPersistentDataContainer()
                                        .get(key, org.bukkit.persistence.PersistentDataType.INTEGER))
                        && tags.hasCustomTag(key, org.bukkit.inventory.meta.tags.ItemTagType.INTEGER)
                        && !tags.hasCustomTag(key, org.bukkit.inventory.meta.tags.ItemTagType.STRING)
                        && back != null
                        && "x".equals(back.getCustomTag(key, org.bukkit.inventory.meta.tags.ItemTagType.STRING))
                        && meta.getPersistentDataContainer()
                                .has(nestedKey, org.bukkit.persistence.PersistentDataType.TAG_CONTAINER),
                "item tag container over the persistent data container");
        tags.removeCustomTag(key);
        tags.removeCustomTag(nestedKey);
        check(tags.isEmpty() && meta.getPersistentDataContainer().isEmpty(), "item tag container removes");
        // A plugin's permission manager in place of the server's.
        var pm = Layer.server.getPluginManager();
        var fixed = new org.bukkit.permissions.Permission("test.fixed");
        var manager = (io.papermc.paper.plugin.PermissionManager) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {io.papermc.paper.plugin.PermissionManager.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPermission" -> fixed;
                    case "hashCode" -> 1;
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        pm.overridePermissionManager(null, manager);
        boolean overridden = pm.getPermission("any.thing") == fixed;
        pm.overridePermissionManager(null, null);
        check(overridden && pm.getPermission("any.thing") == null, "overridePermissionManager and its reset");
        // Argument checks Paper makes before anything happens.
        check(
                refuses(() -> world.getHighestBlockYAt(0, 0, null), NullPointerException.class)
                        && refuses(
                                () -> Layer.server.craftItemResult(new org.bukkit.inventory.ItemStack[8], world),
                                IllegalArgumentException.class)
                        && refuses(
                                () -> Layer.server.getCraftingRecipe(new org.bukkit.inventory.ItemStack[4], world),
                                IllegalArgumentException.class)
                        && refuses(() -> Layer.server.setMaxPlayers(-1), IllegalArgumentException.class)
                        && refuses(() -> player.openInventory(other.getOpenInventory()), IllegalArgumentException.class)
                        && refuses(
                                () -> ((VPlayer) player).startRiptideAttack(0, 1, null), IllegalArgumentException.class)
                        && refuses(() -> player.listPlayer(null), NullPointerException.class),
                "#692 argument checks");
        player.openInventory((org.bukkit.inventory.InventoryView) null);
        check(
                !Layer.server.isTickingWorlds()
                        && world.getListeningPluginChannels().isEmpty(),
                "ticking worlds and channels");
        // Combat entries and fall locations.
        var source = new VBridge.VDamageSource(
                org.bukkit.damage.DamageType.FALL, null, null, null, net.kyori.adventure.pointer.Pointers.empty());
        var entry = VEntityCombat.create(source, 3f, io.papermc.paper.world.damagesource.FallLocationType.LADDER, 4f);
        check(
                entry.getDamageSource() == source
                        && entry.getDamage() == 3f
                        && entry.getFallDistance() == 4f
                        && VEntityCombat.fall("ladder") == io.papermc.paper.world.damagesource.FallLocationType.LADDER
                        && VEntityCombat.fall("unknown") == null,
                "combat entries");
        // Offline statistics in the player's statistics file.
        UUID id = UUID.randomUUID();
        var offline = Layer.server.getOfflinePlayer(id);
        java.nio.file.Path file = Layer.server
                .getLevelDirectory()
                .resolve("players")
                .resolve("stats")
                .resolve(id + ".json");
        offline.setStatistic(org.bukkit.Statistic.JUMP, 5);
        offline.incrementStatistic(org.bukkit.Statistic.JUMP, 2);
        offline.incrementStatistic(org.bukkit.Statistic.DEATHS);
        offline.decrementStatistic(org.bukkit.Statistic.DEATHS);
        boolean belowZero =
                refuses(() -> offline.decrementStatistic(org.bukkit.Statistic.DEATHS), IllegalArgumentException.class);
        String json = java.nio.file.Files.readString(file);
        check(
                belowZero
                        && offline.getStatistic(org.bukkit.Statistic.JUMP) == 7
                        && offline.getStatistic(org.bukkit.Statistic.DEATHS) == 0
                        && offline.getStatistic(org.bukkit.Statistic.LEAVE_GAME) == 0
                        && json.contains("\"minecraft:custom\":{\"minecraft:jump\":7,\"minecraft:deaths\":0}"),
                "offline statistics file: " + json);
        java.nio.file.Files.delete(file);
        // What needs the server's newer interface versions reaches them.
        java.util.Map<String, Runnable> calls = new java.util.LinkedHashMap<>();
        calls.put("isVoidDamageEnabled", world::isVoidDamageEnabled);
        calls.put("getTileEntityCount", world::getTileEntityCount);
        calls.put("findLightningRod", () -> world.findLightningRod(new org.bukkit.Location(world, 0, 64, 0)));
        calls.put("world PDC", () -> world.getPersistentDataContainer().isEmpty());
        calls.put("getCombatTracker", () -> player.getCombatTracker().isInCombat());
        calls.put("getFrictionState", zombie::getFrictionState);
        calls.put("getPossibleExperienceReward", zombie::getPossibleExperienceReward);
        calls.put("isInDaylight", zombie::isInDaylight);
        calls.put("setMaxPlayers", () -> Layer.server.setMaxPlayers(30));
        calls.put("setPauseWhenEmptyTime", () -> Layer.server.setPauseWhenEmptyTime(60));
        calls.put("setRespawnWorld", () -> Layer.server.setRespawnWorld(world));
        calls.put("updateResources", Layer.server::updateResources);
        calls.put("craftItemResult", () -> Layer.server.craftItemResult(new org.bukkit.inventory.ItemStack[9], world));
        calls.put("setWardenWarningLevel", () -> player.setWardenWarningLevel(1));
        calls.put("setEnchantmentSeed", () -> player.setEnchantmentSeed(1));
        calls.put("getSentChunkKeys", player::getSentChunkKeys);
        calls.forEach((name, call) -> check(wired(call), name + " reaches the server"));
        check(player.getVirtualHost() == null, "no virtual host from an older server");
    }

    /** Particles and level events as Vanilla takes them (#529). */
    private static void worldEffects() {
        String dust = VParticles.text(
                org.bukkit.Particle.DUST, new org.bukkit.Particle.DustOptions(org.bukkit.Color.RED, 1.5f));
        check(
                dust.startsWith("minecraft:dust{") && dust.contains("color:16711680") && dust.contains("scale:1.5"),
                "dust particle: " + dust);
        String trail = VParticles.text(
                org.bukkit.Particle.TRAIL,
                new org.bukkit.Particle.Trail(new org.bukkit.Location(null, 1, 2, 3), org.bukkit.Color.BLUE, 20));
        check(trail.contains("duration:20") && trail.contains("color:255"), "trail particle: " + trail);
        check(VParticles.text(org.bukkit.Particle.FLAME, null).equals("minecraft:flame"), "plain particle");
        boolean missing = false;
        try {
            VParticles.text(org.bukkit.Particle.DUST, null);
        } catch (IllegalArgumentException e) {
            missing = true;
        }
        check(missing, "particle without its data is refused");
        check(
                VParticles.effectData(org.bukkit.Effect.SMOKE, org.bukkit.block.BlockFace.WEST) == 4
                        && VParticles.effectData(org.bukkit.Effect.BONE_MEAL_USE, 15) == 15,
                "level event data");
    }

    /**
     * Paper's Brigadier commands (#529): the native tree keeps argument types, bounds, the nodes
     * that run, requirements and server suggestions; arguments without a native type and
     * redirects become a greedy rest; the new argument types and command senders.
     */
    private static void paperCommands() throws Exception {
        Impl.of(io.papermc.paper.command.brigadier.argument.OpenBukkitArguments.class);
        var target = io.papermc.paper.command.brigadier.Commands.literal("x")
                .executes(c -> 1)
                .build();
        com.mojang.brigadier.arguments.ArgumentType<String> converted =
                new io.papermc.paper.command.brigadier.argument.CustomArgumentType.Converted<String, Integer>() {
                    @Override
                    public String convert(Integer value) {
                        return "#" + value;
                    }

                    @Override
                    public com.mojang.brigadier.arguments.ArgumentType<Integer> getNativeType() {
                        return com.mojang.brigadier.arguments.IntegerArgumentType.integer();
                    }
                };
        var root = io.papermc.paper.command.brigadier.Commands.literal("give2")
                .then(io.papermc.paper.command.brigadier.Commands.argument(
                                "target", io.papermc.paper.command.brigadier.argument.ArgumentTypes.player())
                        .then(io.papermc.paper.command.brigadier.Commands.argument(
                                        "count", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 64))
                                .executes(c -> 1)
                                .then(io.papermc.paper.command.brigadier.Commands.argument(
                                                "pos",
                                                io.papermc.paper.command.brigadier.argument.ArgumentTypes
                                                        .columnBlockPosition())
                                        .executes(c -> 1)
                                        .then(io.papermc.paper.command.brigadier.Commands.literal("never")))))
                .then(io.papermc.paper.command.brigadier.Commands.literal("admin")
                        .requires(s -> s.getSender().isOp())
                        .then(io.papermc.paper.command.brigadier.Commands.argument(
                                        "key",
                                        io.papermc.paper.command.brigadier.argument.ArgumentTypes.resourceKey(
                                                io.papermc.paper.registry.RegistryKey.ENCHANTMENT))
                                .executes(c -> 1)))
                .then(io.papermc.paper.command.brigadier.Commands.literal("alias")
                        .redirect(target))
                .then(io.papermc.paper.command.brigadier.Commands.argument("conv", converted))
                .build();
        var nodes = CommandTrees.of("give2", root, "p");
        check(nodes != null && nodes.size() == 9, "Brigadier tree has 9 native nodes: " + nodes);
        check(
                nodes.get(0).kind() == org.openbukkit.abi.SoulCommands.node.LITERAL
                        && !nodes.get(0).executes()
                        && nodes.get(0).permission().equals("p"),
                "root literal with the command's permission");
        check(
                nodes.get(1).argType() == org.openbukkit.abi.SoulCommands.arg.PLAYER
                        && nodes.get(1).suggests() == 0
                        && nodes.get(1).parent() == 0,
                "player argument is native, client suggests");
        check(
                nodes.get(2).argType() == org.openbukkit.abi.SoulCommands.arg.INTEGER
                        && nodes.get(2).min() == 1
                        && nodes.get(2).max() == 64
                        && nodes.get(2).executes()
                        && nodes.get(2).parent() == 1,
                "integer bounds, runs");
        check(
                nodes.get(3).argType() == org.openbukkit.abi.SoulCommands.arg.GREEDY_STRING
                        && nodes.get(3).executes()
                        && nodes.get(3).suggests() > Commands.PROVIDERS,
                "column position falls back to a greedy rest");
        check(
                nodes.get(4).name().equals("admin")
                        && nodes.get(4).permission().startsWith(CommandTrees.REQUIREMENT)
                        && nodes.get(1).permission().isEmpty(),
                "requirement as a permission node");
        check(
                nodes.get(5).argType() == org.openbukkit.abi.SoulCommands.arg.IDENTIFIER
                        && nodes.get(5).suggests() > 0,
                "registry key: identifier with server suggestions");
        check(
                nodes.get(7).parent() == 6
                        && nodes.get(7).argType() == org.openbukkit.abi.SoulCommands.arg.GREEDY_STRING,
                "redirect: greedy rest");
        check(
                nodes.get(8).argType() == org.openbukkit.abi.SoulCommands.arg.INTEGER
                        && nodes.get(8).suggests() > 0
                        && !nodes.get(8).executes(),
                "custom argument: its native type, server suggestions");
        var message = io.papermc.paper.command.brigadier.argument.ArgumentTypes.signedMessage()
                .parse(new com.mojang.brigadier.StringReader("hello there"));
        check(
                message.content().equals("hello there")
                        && message.resolveSignedMessage("m", null)
                                .join()
                                .message()
                                .equals("hello there"),
                "signed message argument");
        check(
                io.papermc.paper.command.brigadier.argument.ArgumentTypes.objectiveCriteria()
                                .parse(new com.mojang.brigadier.StringReader("dummy rest"))
                        == org.bukkit.scoreboard.Criteria.DUMMY,
                "criteria argument");
        try {
            Layer.server.selectEntities(Layer.server.getConsoleSender(), "@q");
            check(false, "invalid selector is rejected");
        } catch (IllegalArgumentException e) {
            check(true, "invalid selector is rejected");
        }
        java.util.List<net.kyori.adventure.text.Component> got = new java.util.ArrayList<>();
        var sender = Layer.server.createCommandSender(got::add);
        sender.sendMessage("hi");
        check(got.size() == 1 && sender.hasPermission("any.node") && sender.isOp(), "feedback-forwarding sender");
        var blockSender = VSenders.block(null);
        check(blockSender.getName().equals("@") && blockSender.hasPermission("any.node"), "command block sender");
        var plain = new org.bukkit.command.Command("nullcompleter") {
            @Override
            public boolean execute(org.bukkit.command.CommandSender s, String label, String[] args) {
                return true;
            }
        };
        check(
                Layer.server.suggestPlayerNamesWhenNullTabCompletions()
                        && plain.tabComplete(Layer.server.getConsoleSender(), "nullcompleter", new String[] {"zz"})
                                .isEmpty(),
                "null tab completion suggests online player names (none match)");
        check(
                sender.getServer() == Layer.server
                        && blockSender.getServer() == Layer.server
                        && Layer.server
                                .getConsoleSender()
                                .name()
                                .equals(net.kyori.adventure.text.Component.text("CONSOLE")),
                "senders know their server, console's name");
    }

    /**
     * Bootstrap events (#529): registry event types exist (plugins' bootstrappers no longer fail
     * on RegistryEvents), composed enchantments become data pack JSON, tag events have their own
     * type per registry, pack metadata is read from a pack folder.
     */
    private static void bootstrapEvents() throws Exception {
        var compose = io.papermc.paper.registry.event.RegistryEvents.ENCHANTMENT.compose();
        var entryAdd = io.papermc.paper.registry.event.RegistryEvents.ENCHANTMENT.entryAdd();
        check(
                compose.name().equals("registry_compose:minecraft:enchantment")
                        && entryAdd.newHandler(e -> {}).filter(k -> true).priority(1) != null,
                "registry event types");
        check(
                io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents.TAGS
                        .preFlatten(io.papermc.paper.registry.RegistryKey.BLOCK)
                        .name()
                        .equals("tags_pre_flatten:minecraft:block"),
                "tag event type per registry");
        var plugin = (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, m, a) -> m.getName().equals("getName") ? "Test" : null);
        BootstrapEvents.fire(plugin, compose.name(), event -> {
            @SuppressWarnings("unchecked")
            var e = (io.papermc.paper.registry.event.RegistryComposeEvent<
                            org.bukkit.enchantments.Enchantment,
                            io.papermc.paper.registry.data.EnchantmentRegistryEntry.Builder>)
                    event;
            e.registry()
                    .register(
                            io.papermc.paper.registry.TypedKey.create(
                                    io.papermc.paper.registry.RegistryKey.ENCHANTMENT, "test:zap"),
                            b -> b.description(net.kyori.adventure.text.Component.text("Zap"))
                                    .supportedItems(e.getOrCreateTag(io.papermc.paper.registry.tag.TagKey.create(
                                            io.papermc.paper.registry.RegistryKey.ITEM, "minecraft:enchantable/sword")))
                                    .weight(5)
                                    .maxLevel(3)
                                    .anvilCost(2)
                                    .minimumCost(
                                            io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost.of(
                                                    1, 10))
                                    .maximumCost(
                                            io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost.of(
                                                    21, 10))
                                    .activeSlots(org.bukkit.inventory.EquipmentSlotGroup.MAINHAND));
        });
        var json = PluginPacks.generated("Test", "data/test/enchantment/zap.json");
        check(
                json != null
                        && json.getAsJsonObject()
                                .get("supported_items")
                                .getAsString()
                                .equals("#minecraft:enchantable/sword")
                        && json.getAsJsonObject().get("max_level").getAsInt() == 3
                        && json.getAsJsonObject()
                                        .get("min_cost")
                                        .getAsJsonObject()
                                        .get("per_level_above_first")
                                        .getAsInt()
                                == 10
                        && json.getAsJsonObject()
                                .get("slots")
                                .getAsJsonArray()
                                .get(0)
                                .getAsString()
                                .equals("mainhand")
                        && json.getAsJsonObject().has("effects"),
                "composed enchantment as data pack JSON: " + json);
        check(
                PluginPacks.folderName("My Plugin", "Extra Pack").equals("plugin_my_plugin_extra_pack"),
                "plugin pack folder name");
        java.nio.file.Path pack = java.nio.file.Files.createTempDirectory("pack");
        java.nio.file.Files.writeString(
                pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"d\",\"pack_format\":48}}");
        check(
                VDatapacks.meta(pack).getAsJsonObject("pack").get("pack_format").getAsInt() == 48,
                "pack.mcmeta of a folder");
        java.nio.file.Files.delete(pack.resolve("pack.mcmeta"));
        java.nio.file.Files.delete(pack);
    }

    /** A player's client-side API (#529): experience as Vanilla counts it, the packets' methods reach players. */
    private static void playerClient() throws NoSuchMethodException {
        boolean levels = true;
        for (int level = 0; level < 60; level++) {
            levels &= VPlayerClient.pointsBelow(level + 1) - VPlayerClient.pointsBelow(level)
                    == VPlayerClient.pointsForLevel(level);
        }
        check(levels && VPlayerClient.pointsBelow(30) == 1395, "experience levels");
        for (String name : new String[] {"showDemoScreen", "showWinScreen", "resetTitle", "hideTitle", "clearTitle"}) {
            check(
                    VPlayerClient.class.getDeclaredMethod(name).isDefault()
                            && VPlayerClient.class.isAssignableFrom(VPlayer.class),
                    "Player." + name + " is the client packet");
        }
        byte[] b = new ClientPackets.Buf().f64(1.5).out.toByteArray();
        check(b.length == 8 && b[0] == 0x3F && b[1] == (byte) 0xF8, "double field");
    }

    /** #708: a layer without plugins still knows who is online, so the plugin manager answers players. */
    private static void bareLayer() {
        var bare = Layer.baseKinds(true);
        check(
                bare.contains(org.openbukkit.abi.SoulEvents.event.PLAYER_JOIN)
                        && bare.contains(org.openbukkit.abi.SoulEvents.event.PLAYER_LEAVE)
                        && !bare.contains(org.openbukkit.abi.SoulEvents.event.PLAYER_COMMAND),
                "a layer without plugins tracks joins and quits only");
        check(
                Layer.baseKinds(false).containsAll(bare)
                        && Layer.baseKinds(false).contains(org.openbukkit.abi.SoulEvents.event.PLAYER_COMMAND),
                "a layer with plugins gets every player event");
    }

    /**
     * Every generated record (org.openbukkit.abi): its SIZE and field offsets are those of its
     * LAYOUT, the layout the host's records are checked against (#809).
     */
    private static void abiLayouts() throws Exception {
        java.nio.file.Path where = java.nio.file.Path.of(org.openbukkit.abi.SoulCore.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        java.nio.file.FileSystem jar =
                java.nio.file.Files.isDirectory(where) ? null : java.nio.file.FileSystems.newFileSystem(where);
        java.nio.file.Path dir = (jar == null ? where : jar.getPath("/")).resolve("org/openbukkit/abi");
        java.util.List<String> names;
        try (var files = java.nio.file.Files.list(dir)) {
            names = files.map(f -> f.getFileName().toString())
                    .filter(n -> n.endsWith(".class"))
                    .map(n -> "org.openbukkit.abi." + n.substring(0, n.length() - ".class".length()))
                    .toList();
        }
        if (jar != null) {
            jar.close();
        }
        int records = 0;
        for (String name : names) {
            Class<?> c = Class.forName(name, false, SelfTest.class.getClassLoader());
            java.lang.reflect.Field layoutField;
            try {
                layoutField = c.getField("LAYOUT");
            } catch (NoSuchFieldException e) {
                continue;
            }
            if (!(layoutField.get(null) instanceof java.lang.foreign.StructLayout layout)) {
                continue;
            }
            records++;
            check0(c.getField("SIZE").getLong(null) == layout.byteSize(), name + ".SIZE is its LAYOUT's size");
            for (java.lang.reflect.Field f : c.getFields()) {
                if (f.getType() != long.class
                        || !Character.isLowerCase(f.getName().charAt(0))) {
                    continue;
                }
                String field = f.getName();
                if (layout.memberLayouts().stream()
                        .noneMatch(m -> m.name().equals(java.util.Optional.of(f.getName())))) {
                    field = field.substring(0, field.length() - 1); // a Java keyword: interface_
                }
                check0(
                        f.getLong(null)
                                == layout.byteOffset(java.lang.foreign.MemoryLayout.PathElement.groupElement(field)),
                        name + "." + f.getName() + " is its offset in LAYOUT");
            }
        }
        check(records > 100, "generated record layouts consistent (" + records + " records)");
    }

    private static void check0(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    public static void main(String[] args) throws Throwable {
        abiLayouts();
        bareLayer();
        String packaged =
                java.nio.file.Files.readAllLines(new File(args[0], "openbukkit/plugin.toml").toPath()).stream()
                        .filter(l -> l.startsWith("version = "))
                        .findFirst()
                        .orElseThrow()
                        .replace("version = ", "")
                        .replace("\"", "");
        check(
                new VBuildInfo()
                        .asString(io.papermc.paper.ServerBuildInfo.StringRepresentation.VERSION_FULL)
                        .equals(ServerGame.get().brand() + " 26.3 (Open Bukkit Layer " + packaged + ")"),
                "version string names the layer version " + packaged);
        for (Class<?> c : new Class<?>[] {
            VServer.class,
            VWorld.class,
            VBlock.class,
            VEntity.class,
            VPlayer.class,
            VConsole.class,
            VPluginManager.class,
            VScheduler.class,
            VBridge.class,
            VOfflinePlayer.class,
            VProfile.class,
            VChunk.class,
            VWorldBorder.class,
            VUnsafe.class,
            VScoreboard.class,
            VScoreboard.VTeam.class,
            VPlayerInventory.class,
            org.openbukkit.registry.VBlockType.class,
            org.openbukkit.registry.VItemType.class,
            org.bukkit.craftbukkit.CraftServerBase.class
        }) {
            Class<?> impl = Impl.of(c);
            check(
                    c.isAssignableFrom(impl) && !java.lang.reflect.Modifier.isAbstract(impl.getModifiers()),
                    "generated " + impl.getName());
        }
        Layer.server = Impl.create(org.bukkit.craftbukkit.CraftServerBase.class);
        org.bukkit.Bukkit.setServer(Layer.server);
        Layer.server.init(new File("."));
        // #832: stacks, metas and players are serialized under CraftBukkit's aliases (BukkitObjectInputStream reads
        // them back)
        check(
                org.bukkit.configuration.serialization.ConfigurationSerialization.getAlias(VItemStack.class)
                                .equals("org.bukkit.inventory.ItemStack")
                        && org.bukkit.configuration.serialization.ConfigurationSerialization.getAlias(
                                        Impl.of(VItemMeta.class))
                                .equals("ItemMeta")
                        && org.bukkit.configuration.serialization.ConfigurationSerialization.getAlias(
                                        Impl.of(VPlayer.class))
                                .equals("Player")
                        && org.bukkit.configuration.serialization.ConfigurationSerialization.getClassByAlias(
                                        "org.openbukkit.VItemStack")
                                == org.bukkit.inventory.ItemStack.class,
                "configuration serialization aliases as on Paper");
        Class<?> serverClass = Layer.server.getClass();
        check(
                serverClass.getName().equals("org.bukkit.craftbukkit.CraftServer")
                        && serverClass.getDeclaredField("commandMap").get(Layer.server) == Layer.server.getCommandMap()
                        && serverClass.getDeclaredMethod("getCommandMap") != null
                        && serverClass.getDeclaredMethod("getMinecraftVersion") != null,
                "server class as on Paper (name, commandMap field, declared getCommandMap/getMinecraftVersion)");
        check(
                Layer.server.getPluginManager() instanceof org.bukkit.plugin.SimplePluginManager,
                "plugin manager is a SimplePluginManager");
        World world = (VWorld) VWorld.NEW.invokeExact(0, "minecraft:overworld");
        check(world.getName().equals("world") && world.getEnvironment() == World.Environment.NORMAL, "world name");
        Block block = world.getBlockAt(1, 2, 3);
        check(block.getRelative(org.bukkit.block.BlockFace.UP).getY() == 3, "block relative");
        Player player = VPlayer.create((VWorld) world, UUID.randomUUID(), "Alex");
        check(player.getName().equals("Alex"), "player name");
        // OldCombatMechanics reads the food rates and writes them back unchanged.
        player.setSaturatedRegenRate(player.getSaturatedRegenRate());
        check(
                player.getSaturatedRegenRate() == 10
                        && player.getUnsaturatedRegenRate() == 80
                        && player.getStarvationRate() == 80,
                "Vanilla food regeneration rates");
        // Paper's loadData reads the data file over the online player (the scenario test's
        // "Player.loadData" compares it with Paper); a player object that is not online has no
        // live state to load into and stays as it is.
        player.loadData();
        check(
                !player.isOnline() && player.getName().equals("Alex"),
                "loadData of a player that is not online changes nothing");
        // Item stacks without Mojang's classes (#383): linking the item classes (verifying their code, as
        // new ItemStack(type) does through VItemType) and loading CraftItemStack by name resolve no
        // Mojang type. Making a stack needs the server's registries, which this test has not.
        for (String name : new String[] {
            "org.openbukkit.VItemStack",
            "org.openbukkit.VItemMeta",
            "org.openbukkit.registry.VItemType",
            "org.bukkit.craftbukkit.inventory.CraftItemStack"
        }) {
            check(Class.forName(name).getSimpleName() != null, "item class links without Mojang's classes: " + name);
        }
        // LuckPerms reflects over CraftEntity's own members without NMS mode and replaces the
        // shared permissions of entities that are not players.
        java.lang.reflect.Method permBase =
                org.bukkit.craftbukkit.entity.CraftEntity.class.getDeclaredMethod("getPermissibleBase");
        permBase.setAccessible(true);
        java.lang.reflect.Field permField = org.bukkit.craftbukkit.entity.CraftEntity.class.getDeclaredField("perm");
        permField.setAccessible(true);
        check(
                permBase.invoke(null) == permField.get(null),
                "CraftEntity.getPermissibleBase and perm without Mojang's classes");
        // Multiverse-Inventories and others reflect over the entity classes' own members (#521).
        for (Class<?> c : new Class<?>[] {
            org.bukkit.craftbukkit.entity.CraftEntity.class,
            org.bukkit.craftbukkit.entity.CraftLivingEntity.class,
            org.bukkit.craftbukkit.entity.CraftHumanEntity.class,
            org.bukkit.craftbukkit.entity.CraftPlayer.class
        }) {
            check(
                    c.getDeclaredMethods() != null && c.getDeclaredFields() != null,
                    c.getSimpleName() + " members reflect without Mojang's classes");
        }
        // In NMS mode the CraftBukkit entity classes declare getHandle (ViaVersion's getDeclaredMethod).
        for (String name :
                new String[] {"org.bukkit.craftbukkit.entity.CraftEntity", "org.bukkit.craftbukkit.entity.CraftPlayer"
                }) {
            byte[] plain;
            try (InputStream in =
                    SelfTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
                plain = in.readAllBytes();
            }
            check(
                    java.lang.classfile.ClassFile.of()
                                    .parse(org.openbukkit.boot.LayerLoader.declareHandle(name, plain))
                                    .methods()
                                    .stream()
                                    .anyMatch(m -> m.methodName().equalsString("getHandle"))
                            && java.lang.classfile.ClassFile.of().parse(plain).methods().stream()
                                    .noneMatch(m -> m.methodName().equalsString("getHandle")),
                    name + " declares getHandle in NMS mode only");
        }
        // Without NMS mode the entity classes' superclasses keep no member naming Mojang's types:
        // WorldGuard's getMethod("getHandle") on CraftPlayer must fail with NoSuchMethodException.
        for (String name : new String[] {
            "org.bukkit.craftbukkit.entity.CraftEntityHandle",
            "org.bukkit.craftbukkit.entity.CraftPlayerHandle",
            "org.bukkit.craftbukkit.CraftWorld"
        }) {
            byte[] plain;
            try (InputStream in =
                    SelfTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
                plain = in.readAllBytes();
            }
            var model = java.lang.classfile.ClassFile.of()
                    .parse(org.openbukkit.boot.LayerLoader.withoutMojangMembers(name, plain));
            check(
                    model.methods().stream()
                                    .noneMatch(m -> org.openbukkit.boot.LayerLoader.mojangTypes(
                                            m.methodType().stringValue()))
                            && model.methods().stream()
                                    .anyMatch(m -> m.methodName().equalsString("<init>")),
                    name + " has no Mojang-typed member without NMS mode");
        }
        nmsDetection();
        apiGaps(world);
        // WorldEdit's and FAWE's click debouncer reads the tick in every PlayerInteractEvent: unimplemented,
        // it threw before the wand cancelled the left click, and the block broke.
        check(
                !java.lang.reflect.Modifier.isAbstract(
                        VServer.class.getDeclaredMethod("getCurrentTick").getModifiers()),
                "Server.getCurrentTick is implemented");
        check(Layer.server.getPluginCommand("none") == null, "no commands");
        scoreboards();
        blockFacts();
        menus();
        mapCanvases();
        menuViews();
        structures();
        apiPartD();
        apiGaps730();
        messagePaths();
        configFiles();
        menuTypes(player);
        registryBuilders();
        playerFeatures();
        blockStates();
        trialBlocks();
        eventKinds();
        abi2Areas();
        dialogs();
        itemMetas();
        itemMetasMore();
        dataComponents();
        useComponents();
        worldEffects();
        playerClient();
        entityKinds((VWorld) world);
        wardenAnger((VWorld) world);
        offThreadLocation((VWorld) world);
        entityMore((VWorld) world);
        unsupported683((VWorld) world);
        unsupported692((VWorld) world);
        apiGaps736((VWorld) world);
        SelfTest739.run((VWorld) world);
        SelfTest746.run((VWorld) world);
        SelfTest748.run((VWorld) world);
        SelfTest750.run();
        SelfTest752.run();
        SelfTest790.run((VWorld) world);
        SelfTest824.run();
        SelfTest844.run();
        worldParts();
        worldServerAccess(world);
        legacyMaterials(args.length > 1 ? args[1] : null);
        oldApiNames();
        paperCommands();
        bootstrapEvents();
        pluginRun595();
        org.bukkit.permissions.Permission node =
                new org.bukkit.permissions.Permission("test.node", org.bukkit.permissions.PermissionDefault.TRUE);
        Layer.server.getPluginManager().addPermission(node);
        check(
                Layer.server.getPluginManager().getPermission("TEST.node") == node
                        && Layer.server
                                .getPluginManager()
                                .getDefaultPermissions(false)
                                .contains(node),
                "permission registry");
        if (args.length > 0) {
            for (String name : new String[] {"HelloBukkit.jar", "VBench.jar"}) {
                try (JarFile jar = new JarFile(new File(args[0], name));
                        InputStream in = jar.getInputStream(jar.getJarEntry("plugin.yml"))) {
                    PluginDescriptionFile d = new PluginDescriptionFile(in);
                    check(!d.getCommands().isEmpty(), "plugin.yml of " + d.getFullName());
                }
            }
        }
        System.out.println("self test passed");
    }

    /**
     * Plugins without api-version (#544): legacy materials and data values convert with the table
     * of Minecraft's data fixers (from the jars on {@code minecraft}, a class path), and such a
     * plugin's classes see legacy materials.
     */
    @SuppressWarnings("deprecation")
    private static void legacyMaterials(String minecraft) throws Exception {
        if (minecraft == null) {
            System.out.println("skipped: legacy materials (no Minecraft jars given)");
            return;
        }
        java.util.List<java.net.URL> urls = new java.util.ArrayList<>();
        for (String p : minecraft.split(File.pathSeparator)) {
            urls.add(new File(p).toURI().toURL());
        }
        long start = System.nanoTime();
        LegacyMaterials.useJars(urls.toArray(java.net.URL[]::new));
        check(
                true,
                "legacy material table from Minecraft's data fixers in " + (System.nanoTime() - start) / 1_000_000
                        + " ms");
        check(
                LegacyMaterials.modern(Material.LEGACY_WOOL, 14, true) == Material.RED_WOOL
                        && LegacyMaterials.modern(Material.LEGACY_LOG, 2, false) == Material.BIRCH_LOG
                        && LegacyMaterials.modern(Material.LEGACY_LOG, 6, false) == Material.BIRCH_LOG
                        && LegacyMaterials.modern(Material.LEGACY_STEP, 0, false) == Material.SMOOTH_STONE_SLAB
                        && LegacyMaterials.modern(Material.LEGACY_LONG_GRASS, 1, false) == Material.SHORT_GRASS
                        && LegacyMaterials.modern(Material.LEGACY_INK_SACK, 15, true) == Material.BONE_MEAL
                        && LegacyMaterials.modern(Material.LEGACY_MONSTER_EGG, 50, true) == Material.CREEPER_SPAWN_EGG
                        && LegacyMaterials.modern(Material.LEGACY_SIGN, 0, true) == Material.OAK_SIGN
                        && LegacyMaterials.modern(Material.LEGACY_SKULL_ITEM, 3, true) == Material.PLAYER_HEAD
                        && LegacyMaterials.modern(Material.LEGACY_DIAMOND_SWORD, 5, true) == Material.DIAMOND_SWORD,
                "legacy materials with data values to today's");
        check(
                LegacyMaterials.legacy(Material.RED_WOOL, false) == Material.LEGACY_WOOL
                        && LegacyMaterials.legacy(Material.OAK_SIGN, true) == Material.LEGACY_SIGN
                        && LegacyMaterials.legacy(Material.OAK_SIGN, false) == Material.LEGACY_SIGN_POST
                        && LegacyMaterials.legacy(Material.STONE, false) == Material.LEGACY_STONE
                        && LegacyMaterials.legacy(Material.NETHERITE_INGOT, true) == Material.LEGACY_AIR,
                "today's materials to legacy ones");
        var unsafe = org.bukkit.Bukkit.getUnsafe();
        check(
                unsafe.fromLegacy(new org.bukkit.material.MaterialData(Material.LEGACY_WOOL, (byte) 14), true)
                                == Material.RED_WOOL
                        && unsafe.toLegacy(Material.RED_WOOL) == Material.LEGACY_WOOL
                        && unsafe.fromLegacy(Material.LEGACY_STONE) == Material.STONE
                        && org.bukkit.UnsafeValues.isLegacyPlugin(plugin(null))
                        && !org.bukkit.UnsafeValues.isLegacyPlugin(plugin("1.16")),
                "UnsafeValues legacy conversion and legacy plugins");
        org.bukkit.material.MaterialData stairs = LegacyMaterials.data(blockData(
                Material.OAK_STAIRS, "minecraft:oak_stairs[facing=east,half=top,shape=straight,waterlogged=false]"));
        org.bukkit.material.MaterialData wool =
                LegacyMaterials.data(blockData(Material.RED_WOOL, "minecraft:red_wool"));
        check(
                stairs.getItemType() == Material.LEGACY_WOOD_STAIRS
                        && stairs.getData() == 4
                        && wool.getItemType() == Material.LEGACY_WOOL
                        && wool.getData() == 14,
                "block states to legacy data values: " + stairs + ", " + wool);
        // A plugin class rewritten as for a plugin without api-version.
        Material[] set = new Material[1];
        Block block = (Block) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {Block.class},
                (proxy, method, a) -> switch (method.getName()) {
                    case "getType" -> Material.RED_WOOL;
                    case "setType" -> {
                        set[0] = (Material) a[0];
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        ClassLoader rewriting = new ClassLoader(SelfTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith(LegacySample.class.getName())) {
                    return super.loadClass(name, resolve);
                }
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    if (c == null) {
                        try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                            byte[] b = LegacyMaterialCalls.rewrite(in.readAllBytes(), null);
                            c = defineClass(name, b, 0, b.length);
                        } catch (java.io.IOException e) {
                            throw new ClassNotFoundException(name, e);
                        }
                    }
                    return c;
                }
            }
        };
        String seen = (String) rewriting
                .loadClass(LegacySample.class.getName())
                .getMethod("run", Block.class)
                .invoke(null, block);
        int legacyCount = Material.values().length - LegacyMaterials.FIRST;
        check(
                seen.equals("LEGACY_WOOL 3 LEGACY_STONE " + legacyCount + " LEGACY_WOOL LEGACY_WOOL "
                                + (Material.LEGACY_DIRT.ordinal() - LegacyMaterials.FIRST))
                        && set[0] == Material.STONE,
                "plugin without api-version sees legacy materials: " + seen + ", set " + set[0]);
    }

    /** API names older plugins use (#544): renamed constants and InventoryView, a class before 1.21. */
    private static void oldApiNames() {
        check(
                "LEAPING".equals(LegacyNames.newName("org/bukkit/potion/PotionType", "JUMP"))
                        && "HIDE_ADDITIONAL_TOOLTIP"
                                .equals(LegacyNames.newName("org/bukkit/inventory/ItemFlag", "HIDE_POTION_EFFECTS"))
                        && "SWEEPING_EDGE"
                                .equals(LegacyNames.newName("org/bukkit/enchantments/Enchantment", "SWEEPING")),
                "old PotionType, ItemFlag and Enchantment names");
        java.lang.constant.ClassDesc view = java.lang.constant.ClassDesc.of("org.bukkit.inventory.InventoryView");
        byte[] old = java.lang.classfile.ClassFile.of()
                .build(
                        java.lang.constant.ClassDesc.of("old.Menu"),
                        cb -> cb.withMethodBody(
                                "title",
                                java.lang.constant.MethodTypeDesc.of(java.lang.constant.ConstantDescs.CD_String, view),
                                java.lang.classfile.ClassFile.ACC_PUBLIC | java.lang.classfile.ClassFile.ACC_STATIC,
                                b -> b.aload(0)
                                        .invokevirtual(
                                                view,
                                                "getTitle",
                                                java.lang.constant.MethodTypeDesc.of(
                                                        java.lang.constant.ConstantDescs.CD_String))
                                        .areturn()));
        boolean iface = java.lang.classfile.ClassFile.of()
                .parse(LegacyNames.rewrite(old, SelfTest.class.getClassLoader(), null))
                .methods()
                .stream()
                .flatMap(m -> m.code().orElseThrow().elementList().stream())
                .anyMatch(e -> e instanceof java.lang.classfile.instruction.InvokeInstruction ii
                        && ii.opcode() == java.lang.classfile.Opcode.INVOKEINTERFACE
                        && ii.name().equalsString("getTitle"));
        check(iface, "InventoryView class calls of older plugins become interface calls");
    }

    private static org.bukkit.block.data.BlockData blockData(Material type, String text) {
        return (org.bukkit.block.data.BlockData) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {org.bukkit.block.data.BlockData.class},
                (proxy, method, a) -> switch (method.getName()) {
                    case "getMaterial" -> type;
                    case "getAsString" -> text;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    /** A plugin of an api-version (none: null), for {@code UnsafeValues.isLegacyPlugin}. */
    private static org.bukkit.plugin.Plugin plugin(String apiVersion) throws Exception {
        PluginDescriptionFile d =
                new PluginDescriptionFile(new java.io.StringReader("name: Old\nversion: '1.0'\nmain: old.Main\n"
                        + (apiVersion != null ? "api-version: '" + apiVersion + "'\n" : "")));
        return (org.bukkit.plugin.Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[] {org.bukkit.plugin.Plugin.class},
                (proxy, method, a) -> {
                    if (method.getName().equals("getDescription")) {
                        return d;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    /**
     * A player's position read by a thread outside the layer's callbacks (#613, Simple Voice Chat's
     * UDP thread): the one its world published, not a position cached at some earlier read.
     */
    private static void offThreadLocation(VWorld world) throws InterruptedException {
        VPlayer player = VPlayer.create(world, UUID.randomUUID(), "Steve");
        player.cacheLocation(new org.bukkit.Location(world, 0.5, 64, 0.5));
        ((VEntity) player).published = new org.bukkit.Location(world, 300.5, 150, 0.5, 90, 10);
        org.bukkit.Location[] seen = new org.bukkit.Location[1];
        Thread reader = new Thread(() -> seen[0] = player.getLocation(), "voice reader");
        reader.start();
        reader.join();
        check(
                seen[0] != null
                        && seen[0].getWorld() == world
                        && seen[0].getX() == 300.5
                        && seen[0].getY() == 150
                        && seen[0].getYaw() == 90
                        && seen[0].getPitch() == 10,
                "another thread reads a player's published position: " + seen[0]);
    }

    /** A warden's anger as AngerManagement keeps it (#587): per suspect, at most 150, the level by the highest. */
    private static void wardenAnger(VWorld world) {
        UUID id = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        VEntityKinds.DETACHED.put(id, new java.util.LinkedHashMap<>());
        VEntityKinds.DETACHED.put(other, new java.util.LinkedHashMap<>());
        var warden = (org.bukkit.entity.Warden) VEntity.create(world, id, org.bukkit.entity.EntityType.WARDEN);
        var suspect = VEntity.create(world, other, org.bukkit.entity.EntityType.PIG);
        warden.setAnger(suspect, 90);
        check(
                warden.getAnger(suspect) == 90
                        && warden.getHighestAnger() == 90
                        && warden.getAngerLevel() == org.bukkit.entity.Warden.AngerLevel.ANGRY,
                "Warden.setAnger");
        warden.increaseAnger(suspect, 100);
        check(warden.getAnger(suspect) == 150, "Warden.increaseAnger stops at 150");
        warden.clearAnger(suspect);
        check(
                warden.getAnger(suspect) == 0 && warden.getAngerLevel() == org.bukkit.entity.Warden.AngerLevel.CALM,
                "Warden.clearAnger");
        VEntityKinds.DETACHED.remove(id);
        VEntityKinds.DETACHED.remove(other);
    }

    /**
     * Setters of the #587 mixins without a detached round trip: former variants (cats, zombie
     * villagers) are entity types, so Paper refuses a change; a fireball's acceleration and
     * direction are its movement, which the server keeps.
     */
    private static final java.util.Set<String> SKIP_GAPS = java.util.Set.of(
            "setCatType",
            "setVillager",
            "setAcceleration",
            "setDirection",
            "setPower",
            // #588: the waypoint runs /waypoint on the server; a horse never carries a chest (Paper throws).
            "setWaypointColor",
            "setWaypointStyle",
            "setCarryingChest",
            // #683: only a player's hurt direction can be set (Paper throws for other entities).
            "setHurtDirection",
            // #736: skeleton kinds and elder guardians are entity types (Paper throws for a change).
            "setSkeletonType",
            "setElder",
            // #739: whether an arrow was shot from a crossbow follows from its weapon (the setter does nothing, as on
            // Paper).
            "setShotFromCrossbow",
            // #739: as on Paper, a bite chance is between 0 and 1 (the test's double is 1.5), and it has no effect any
            // more.
            "setBiteChance");

    /**
     * Entity kinds (#529): every entity type's class implements its mixins without two of them
     * colliding, and each setter of a mixin, given a value, makes its getter answer that value
     * (on entities whose data the layer keeps itself).
     */
    private static void entityKinds(VWorld world) throws Exception {
        check(VEntityKinds.conflicts().isEmpty(), "entity mixins do not collide: " + VEntityKinds.conflicts());
        // setYield: a large fireball keeps whole powers; setLastDamage: the server keeps it (checked below and in
        // game).
        // The entities 1.3/1.4 properties (gliding, tame, anger, ...): only the server keeps them.
        // setKnockbackStrength, setPlayerSpawned (endermites, #736): as on Paper, they do nothing.
        java.util.Set<String> skip = java.util.Set.of(
                "setJumpStrength",
                "setAnger",
                "setYield",
                "setLastDamage",
                "setBodyYaw",
                "setSaddle",
                "setGliding",
                "setSwimming",
                "setTamed",
                "setPlayingDead",
                "setSpell",
                "setCurrentSpell",
                "setShivering",
                "setCharging",
                "setAngry",
                // A boat's wood is its entity type: Paper throws for a change.
                "setWoodType",
                "setBoatType",
                "setKnockbackStrength",
                "setPlayerSpawned",
                // The server's own state of hooks, eyes of ender and leads (entities 1.6): no detached data.
                "setDropItem",
                "setDespawnTimer",
                "setTargetLocation",
                "setHookedEntity",
                "setWaitTime",
                "setTimeUntilBite",
                "setLeashHolder");
        int pairs = 0;
        int types = 0;
        for (org.bukkit.entity.EntityType type : org.bukkit.entity.EntityType.values()) {
            Class<?> api = type.getEntityClass();
            if (api == null || !api.isInterface() || type == org.bukkit.entity.EntityType.PLAYER) {
                continue;
            }
            UUID id = UUID.randomUUID();
            VEntityKinds.DETACHED.put(id, new java.util.LinkedHashMap<>());
            org.bukkit.entity.Entity e = VEntity.create(world, id, type);
            check(api.isInstance(e), type + " is a " + api.getSimpleName());
            types++;
            // The mixins' own methods (the class's other members name Mojang's types without NMS mode).
            java.util.Map<String, java.lang.reflect.Method> defaults = new java.util.LinkedHashMap<>();
            java.util.ArrayDeque<Class<?>> todo =
                    new java.util.ArrayDeque<>(java.util.List.of(VEntityKinds.interfaces(type)));
            while (!todo.isEmpty()) {
                Class<?> i = todo.pop();
                todo.addAll(java.util.List.of(i.getInterfaces()));
                if (i.getName().startsWith("org.openbukkit.VEntity")) {
                    for (java.lang.reflect.Method m : i.getDeclaredMethods()) {
                        if (m.isDefault()) {
                            defaults.putIfAbsent(m.getName() + java.util.Arrays.toString(m.getParameterTypes()), m);
                        }
                    }
                }
            }
            for (java.lang.reflect.Method set : defaults.values()) {
                // Zombies: Bukkit's Ageable members do nothing for them, as on Paper.
                if (!set.getName().startsWith("set")
                        || set.getParameterCount() != 1
                        || skip.contains(set.getName())
                        || SKIP_GAPS.contains(set.getName())
                        // #736: horse kinds are entity types (Paper throws for a change).
                        || set.getParameterTypes()[0] == org.bukkit.entity.Horse.Variant.class
                        || e instanceof org.bukkit.entity.Zombie
                                && set.getName().equals("setAgeLock")) {
                    continue;
                }
                java.lang.reflect.Method get = getter(defaults, set);
                if (get == null) {
                    continue;
                }
                for (Object value : values(set.getParameterTypes()[0], world)) {
                    try {
                        set.invoke(e, value);
                    } catch (java.lang.reflect.InvocationTargetException ex) {
                        if (ex.getCause() instanceof UnsupportedOperationException u
                                && u.getMessage() != null
                                && (u.getMessage().startsWith("Open Bukkit Layer:")
                                        || u.getMessage().equals("Not supported by this entity.")
                                        // #739: boat tunings and hopper minecart cooldowns, which Paper no longer
                                        // supports either
                                        || u.getMessage().equals("Not supported anymore")
                                        || u.getMessage().equals("Hopper minecarts don't have cooldowns anymore"))) {
                            continue;
                        }
                        throw new AssertionError(type + " " + set.getName() + "(" + value + ")", ex.getCause());
                    }
                    Object back = get.invoke(e);
                    if (!same(value, back)) {
                        throw new AssertionError(
                                type + " " + set.getName() + "(" + value + ") then " + get.getName() + " = " + back);
                    }
                    pairs++;
                }
            }
            VEntityKinds.DETACHED.remove(id);
        }
        check(
                types > 100 && pairs > 600,
                "entity kinds: " + pairs + " setter and getter round trips on " + types + " types");
        // What the round trips cannot show: the data as Vanilla saves it, and values that are not their own getter's.
        UUID id = UUID.randomUUID();
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        VEntityKinds.DETACHED.put(id, data);
        var stand = (org.bukkit.entity.ArmorStand) VEntity.create(world, id, org.bukkit.entity.EntityType.ARMOR_STAND);
        check(
                stand.getLeftArmRotations().equals(io.papermc.paper.math.Rotations.ofDegrees(-10, 0, -10)),
                "armor stand default pose");
        stand.setHeadRotations(io.papermc.paper.math.Rotations.ofDegrees(45, 0, 0));
        stand.setDisabledSlots(org.bukkit.inventory.EquipmentSlot.HEAD);
        stand.addEquipmentLock(org.bukkit.inventory.EquipmentSlot.FEET, org.bukkit.entity.ArmorStand.LockType.ADDING);
        check(
                Snbt.write(data).equals("{Pose:{Head:[45.0f,0.0f,0.0f]},DisabledSlots:1183760}")
                        && stand.isSlotDisabled(org.bukkit.inventory.EquipmentSlot.HEAD)
                        && !stand.isSlotDisabled(org.bukkit.inventory.EquipmentSlot.FEET)
                        && stand.hasEquipmentLock(
                                org.bukkit.inventory.EquipmentSlot.FEET, org.bukkit.entity.ArmorStand.LockType.ADDING)
                        // a stand without arms has its hands disabled too, as Vanilla's isDisabled
                        && stand.getDisabledSlots()
                                .equals(java.util.EnumSet.of(
                                        org.bukkit.inventory.EquipmentSlot.HEAD,
                                        org.bukkit.inventory.EquipmentSlot.HAND,
                                        org.bukkit.inventory.EquipmentSlot.OFF_HAND)),
                "armor stand pose and disabled slots as Vanilla saves them: " + Snbt.write(data));
        data.clear();
        var fish =
                (org.bukkit.entity.TropicalFish) VEntity.create(world, id, org.bukkit.entity.EntityType.TROPICAL_FISH);
        fish.setPattern(org.bukkit.entity.TropicalFish.Pattern.BETTY);
        fish.setBodyColor(org.bukkit.DyeColor.LIME);
        fish.setPatternColor(org.bukkit.DyeColor.BLACK);
        check(
                ((Number) data.get("Variant")).intValue() == (1 | 4 << 8 | 5 << 16 | 15 << 24),
                "tropical fish variant packing");
        data.clear();
        var horse = (org.bukkit.entity.Horse) VEntity.create(world, id, org.bukkit.entity.EntityType.HORSE);
        horse.setColor(org.bukkit.entity.Horse.Color.BROWN);
        horse.setStyle(org.bukkit.entity.Horse.Style.BLACK_DOTS);
        check(
                ((Number) data.get("Variant")).intValue() == (3 | 4 << 8)
                        && horse.getColor() == org.bukkit.entity.Horse.Color.BROWN,
                "horse color and style share one variant");
        data.clear();
        var villager = (org.bukkit.entity.Villager) VEntity.create(world, id, org.bukkit.entity.EntityType.VILLAGER);
        UUID friend = UUID.randomUUID();
        var rep = new com.destroystokyo.paper.entity.villager.Reputation();
        rep.setReputation(com.destroystokyo.paper.entity.villager.ReputationType.MAJOR_POSITIVE, 20);
        villager.setReputation(friend, rep);
        check(
                villager.getReputation(friend)
                                        .getReputation(
                                                com.destroystokyo.paper.entity.villager.ReputationType.MAJOR_POSITIVE)
                                == 20
                        && villager.getReputations().size() == 1
                        && data.get("Gossips") instanceof java.util.List<?> g
                        && g.size() == 1,
                "villager reputation as gossips");
        villager.clearReputations();
        check(villager.getReputations().isEmpty(), "villager reputations cleared");
        entityKindsMore(world, data);
        data.clear();
        var display =
                (org.bukkit.entity.ItemDisplay) VEntity.create(world, id, org.bukkit.entity.EntityType.ITEM_DISPLAY);
        display.setTransformationMatrix(
                new org.joml.Matrix4f().translation(1, 2, 3).scale(2));
        var t = display.getTransformation();
        check(
                t.getTranslation().equals(new org.joml.Vector3f(1, 2, 3))
                        && t.getScale().equals(new org.joml.Vector3f(2, 2, 2)),
                "display transformation from a matrix");
        data.clear();
        var bullet = (org.bukkit.entity.ShulkerBullet)
                VEntity.create(world, id, org.bukkit.entity.EntityType.SHULKER_BULLET);
        bullet.setCurrentMovementDirection(org.bukkit.block.BlockFace.WEST);
        check(((Number) data.get("Dir")).intValue() == 4, "shulker bullet direction as Vanilla's id");
        data.put("Owner", VEntityKinds.uuidNbt(friend));
        try {
            bullet.setShooter(null);
            check(false, "clearing a saved value throws");
        } catch (UnsupportedOperationException ex) {
            check(
                    ex.getMessage().startsWith("Open Bukkit Layer:"),
                    "clearing a saved value throws: " + ex.getMessage());
        }
        VEntityKinds.DETACHED.remove(id);
    }

    /** More entity kinds (#550): explosion powers as Vanilla saves them (whole ones on a large fireball). */
    private static void entityKindsMore(VWorld world, java.util.Map<String, Object> data) {
        UUID id = UUID.randomUUID();
        VEntityKinds.DETACHED.put(id, data);
        data.clear();
        var tnt = (org.bukkit.entity.TNTPrimed) VEntity.create(world, id, org.bukkit.entity.EntityType.TNT);
        check(tnt.getYield() == 4.0f, "TNT's default yield is Vanilla's explosion power");
        tnt.setYield(2.5f);
        check(
                tnt.getYield() == 2.5f && Float.valueOf(2.5f).equals(data.get("explosion_power")),
                "TNT yield as explosion_power");
        data.clear();
        var fireball =
                (org.bukkit.entity.LargeFireball) VEntity.create(world, id, org.bukkit.entity.EntityType.FIREBALL);
        check(fireball.getYield() == 1, "a large fireball's default yield");
        fireball.setYield(3.7f);
        check(
                fireball.getYield() == 3 && Byte.valueOf((byte) 3).equals(data.get("ExplosionPower")),
                "fireball yield as ExplosionPower");
        VEntityKinds.DETACHED.remove(id);
    }

    /** Boss bars without a key, binary NBT of chunk reads, slime chunks (#529). */
    private static void worldParts() {
        var bar = (VBossBars.PluginBar) Layer.server.createBossBar(
                "§cBoss",
                org.bukkit.boss.BarColor.RED,
                org.bukkit.boss.BarStyle.SEGMENTED_10,
                org.bukkit.boss.BarFlag.DARKEN_SKY);
        bar.setProgress(0.5);
        bar.addFlag(org.bukkit.boss.BarFlag.CREATE_FOG);
        bar.removeFlag(org.bukkit.boss.BarFlag.DARKEN_SKY);
        try {
            bar.setProgress(2);
            check(false, "boss bar progress above 1 is refused");
        } catch (IllegalArgumentException e) {
            check(bar.getProgress() == 0.5, "boss bar progress above 1 is refused");
        }
        UUID id = new UUID(1, 2);
        byte[] add = VBossBars.fields(id, VBossBars.ADD, bar.look()).out.toByteArray();
        // UUID, operation ADD, name (NBT), progress 0.5f, color RED (2), overlay NOTCHED_10 (2), flags fog (4).
        check(
                add.length > 16 + 1 + 4 + 3
                        && add[15] == 2
                        && add[16] == VBossBars.ADD
                        && java.util.Arrays.equals(
                                java.util.Arrays.copyOfRange(add, add.length - 7, add.length),
                                new byte[] {0x3f, 0, 0, 0, 2, 2, 4}),
                "boss bar add packet fields");
        byte[] style = VBossBars.fields(id, VBossBars.STYLE, bar.look()).out.toByteArray();
        check(
                style.length == 19 && style[16] == VBossBars.STYLE && style[17] == 2 && style[18] == 2,
                "boss bar style packet fields");
        check(
                bar.isVisible()
                        && bar.getPlayers().isEmpty()
                        && bar.hasFlag(org.bukkit.boss.BarFlag.CREATE_FOG)
                        && bar.getTitle().equals("§cBoss"),
                "boss bar without a key keeps its state");
        // A compound {block_entities:[{x:1,y:-2,z:3,id:"minecraft:chest"}]} as a region file frames it.
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(9);
            out.writeUTF("block_entities");
            out.writeByte(10);
            out.writeInt(1);
            for (String k : new String[] {"x", "y", "z"}) {
                out.writeByte(3);
                out.writeUTF(k);
                out.writeInt(k.equals("x") ? 1 : k.equals("y") ? -2 : 3);
            }
            out.writeByte(8);
            out.writeUTF("id");
            out.writeUTF("minecraft:chest");
            out.writeByte(0);
            out.writeByte(0);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        check(
                Snbt.write(BinaryNbt.read(bytes.toByteArray()))
                        .equals("{block_entities:[{x:1,y:-2,z:3,id:\"minecraft:chest\"}]}"),
                "binary NBT of a chunk's block entities");
        Impl.of(VBridge.class); // the service class, generated before its first use as Layer.load does
        var parts = com.destroystokyo.paper.SkinParts.allParts();
        parts.setCapeEnabled(false);
        parts.setHatsEnabled(false);
        var frozen = parts.immutableCopy();
        parts.setCapeEnabled(true);
        check(
                frozen.getRaw() == 0x3e
                        && !frozen.hasCapeEnabled()
                        && frozen.hasJacketEnabled()
                        && parts.getRaw() == 0x3f
                        && VSkinParts.hidden(frozen.getRaw()).equals(java.util.List.of("cape", "hat"))
                        && VSkinParts.fromHidden(java.util.List.of("cape", "hat")) == 0x3e,
                "skin parts and hidden layers");
        int slimes = 0;
        for (int x = -50; x < 50; x++) {
            for (int z = -50; z < 50; z++) {
                slimes += VChunk.slime(12345L, x, z) ? 1 : 0;
            }
        }
        check(slimes > 900 && slimes < 1100, "about one chunk in ten is a slime chunk: " + slimes);
    }

    /** The getter of a setter in the mixins: get, is or has with the setter's type. */
    private static java.lang.reflect.Method getter(
            java.util.Map<String, java.lang.reflect.Method> defaults, java.lang.reflect.Method set) {
        String name = set.getName().substring(3);
        for (String prefix : new String[] {"get", "is", "has"}) {
            java.lang.reflect.Method m = defaults.get(prefix + name + "[]");
            if (m != null && m.getReturnType() == set.getParameterTypes()[0]) {
                return m;
            }
        }
        return null;
    }

    /** Values to set of a type (none for types the test cannot make without the server). */
    private static java.util.List<Object> values(Class<?> type, VWorld world) {
        if (type == boolean.class) {
            return java.util.List.of(true, false);
        }
        if (type == int.class) {
            return java.util.List.of(1);
        }
        if (type == long.class) {
            return java.util.List.of(7L);
        }
        if (type == float.class) {
            return java.util.List.of(0.5f);
        }
        if (type == double.class) {
            return java.util.List.of(1.5);
        }
        if (type == byte.class) {
            return java.util.List.of((byte) 5);
        }
        if (type == String.class) {
            return java.util.List.of("say hi");
        }
        if (type == UUID.class) {
            return java.util.List.of(UUID.randomUUID());
        }
        if (type == org.bukkit.Location.class) {
            return java.util.List.of(new org.bukkit.Location(world, 1, 2, 3));
        }
        if (type == org.bukkit.Color.class) {
            return java.util.List.of(org.bukkit.Color.fromARGB(0x7f102030));
        }
        if (type == org.bukkit.util.Vector.class) {
            return java.util.List.of(new org.bukkit.util.Vector(1, 2, 3));
        }
        if (type == org.bukkit.util.EulerAngle.class) {
            return java.util.List.of(new org.bukkit.util.EulerAngle(0.5, 0.25, -1));
        }
        if (type == io.papermc.paper.math.Rotations.class) {
            return java.util.List.of(io.papermc.paper.math.Rotations.ofDegrees(10, 20, 30));
        }
        if (type == org.bukkit.entity.Display.Brightness.class) {
            return java.util.List.of(new org.bukkit.entity.Display.Brightness(3, 4));
        }
        if (type == org.bukkit.util.Transformation.class) {
            return java.util.List.of(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(1, 2, 3),
                    new org.joml.Quaternionf(0, 0, 0.6f, 0.8f),
                    new org.joml.Vector3f(2, 2, 2),
                    new org.joml.Quaternionf()));
        }
        if (type == net.kyori.adventure.text.Component.class) {
            return java.util.List.of(net.kyori.adventure.text.Component.text("hi"));
        }
        if (type.isEnum() && type.getEnumConstants().length > 1) {
            return java.util.List.of(type.getEnumConstants()[1]);
        }
        return java.util.List.of();
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof org.bukkit.util.EulerAngle x && b instanceof org.bukkit.util.EulerAngle y) {
            return Math.abs(x.getX() - y.getX()) < 1e-5
                    && Math.abs(x.getY() - y.getY()) < 1e-5
                    && Math.abs(x.getZ() - y.getZ()) < 1e-5;
        }
        if (a instanceof org.bukkit.Location x && b instanceof org.bukkit.Location y) {
            return x.getWorld() == y.getWorld() && x.getX() == y.getX() && x.getY() == y.getY() && x.getZ() == y.getZ();
        }
        return java.util.Objects.equals(a, b);
    }

    /** World chunk queries and the server's ban lists and settings (#550), without a server. */
    private static void worldServerAccess(World world) {
        check(
                world.getIntersectingChunks(new org.bukkit.util.BoundingBox(0, 0, -1, 16, 10, 31))
                                .size()
                        == 2 * 3,
                "World.getIntersectingChunks: the chunks a box touches");
        // Chunk pregenerators (Chunky) ask these; a generated stub throws, and Chunky counts a chunk
        // whose check fails as done, so a fresh world "finished" without generating anything (#564).
        for (var m : new Object[][] {
            {"getChunkGenerationStateAsync", int.class, int.class},
            {"getChunkGenerationState", int.class, int.class},
            {"isChunkGenerated", int.class, int.class},
            {"getChunkAtAsync", int.class, int.class, boolean.class, boolean.class, java.util.function.Consumer.class},
            {"isChunkLoaded", int.class, int.class},
            {"getChunkAt", int.class, int.class}
        }) {
            Class<?>[] params = java.util.Arrays.copyOfRange(m, 1, m.length, Class[].class);
            try {
                check(
                        world.getClass().getMethod((String) m[0], params).getDeclaringClass() != world.getClass(),
                        "World." + m[0] + " is implemented (chunk pregenerators)");
            } catch (NoSuchMethodException e) {
                check(false, "World." + m[0] + " exists");
            }
        }
        check(
                Layer.server.getBanList(org.bukkit.BanList.Type.IP) instanceof org.bukkit.ban.IpBanList
                        && Layer.server.getBanList(org.bukkit.BanList.Type.PROFILE)
                                instanceof org.bukkit.ban.ProfileBanList
                        && Layer.server.getBanList(io.papermc.paper.ban.BanListType.PROFILE)
                                == Layer.server.getBanList(org.bukkit.BanList.Type.NAME),
                "Server.getBanList: profile and IP lists");
        check(
                VBanList.IPS.parse("example.invalid") == null
                        && VBanList.IPS.parse("10.1.2.3") != null
                        && VBanList.IPS.parse("::1") != null,
                "IP ban list takes address literals only (no name lookup)");
        java.util.Date expires = new java.util.Date(4_000_000_000_000L);
        var listed = VBanEntry.listed(
                VBanList.IPS.parse("10.1.2.3"),
                org.openbukkit.abi.SoulServer.access_list.IP_BAN,
                new UUID(0, 0),
                "10.1.2.3",
                "spam",
                "Console",
                null,
                expires);
        check(
                expires.equals(listed.getExpiration())
                        && listed.getTarget().equals("10.1.2.3")
                        && "spam".equals(listed.getReason()),
                "listed ban entry keeps the list file's expiry, target and reason");
        check(
                Layer.server.getServerResourcePack() == null
                        || !Layer.server.getResourcePack().isEmpty(),
                "Server.getServerResourcePack: none without resource-pack");
    }

    /** NMS mode starts for plugins that reach Minecraft's internals in ways the class scan does not see (#521). */
    private static void nmsDetection() throws Exception {
        java.util.function.Function<java.util.Map<String, String>, String> scan = entries -> {
            try {
                File jar = File.createTempFile("selftest", ".jar");
                jar.deleteOnExit();
                try (var out = new java.util.jar.JarOutputStream(new java.io.FileOutputStream(jar))) {
                    for (var e : entries.entrySet()) {
                        out.putNextEntry(new java.util.jar.JarEntry(e.getKey()));
                        out.write(e.getValue().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                    }
                }
                return NmsMode.usesInternals(jar);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        check(
                scan.apply(java.util.Map.of("a/A.class", "net.minecraft.server.\0org.bukkit.Bukkit")) == null,
                "a version check alone does not start NMS mode");
        check(
                scan.apply(java.util.Map.of(
                                "a/Reflex.class", "net.minecraft.world.item\0net.minecraft.nbt\0net.minecraft.core"))
                        != null,
                "Minecraft packages joined with class names start NMS mode (nightcore)");
        check(
                scan.apply(java.util.Map.of("x/depends/cloud/bukkit/internal/MinecraftArgumentTypes.class", ""))
                        != null,
                "cloud's argument types start NMS mode (AdvancedServerList)");
        check(
                scan.apply(java.util.Map.of(
                                "plugin.yml", "name: F\nlibraries:\n  - dev.jorel:commandapi-paper-shade:12.1.0\n"))
                        != null,
                "the CommandAPI library starts NMS mode (Freecam)");
        check(
                scan.apply(java.util.Map.of(
                                "a/Loader.class",
                                "io/papermc/paper/plugin/loader/PluginLoader\0org.incendo:cloud-paper:2.0.1"))
                        != null,
                "a Paper plugin loader that adds cloud starts NMS mode (Networks)");
        check(
                scan.apply(java.util.Map.of("x/lib/takenaka/accessor/platform/MapperPlatforms.class", "")) != null,
                "takenaka's accessors start NMS mode (ScreamingBedWars)");
        legacyBytecode();
    }

    /** Classes built against an older API: moved types get their new names, CraftBukkit's descriptors resolve (#521). */
    private static void legacyBytecode() throws Exception {
        var mount = java.lang.constant.ClassDesc.of("org.spigotmc.event.entity.EntityMountEvent");
        byte[] old = java.lang.classfile.ClassFile.of()
                .build(
                        java.lang.constant.ClassDesc.of("a.Listener"),
                        c -> c.withMethodBody(
                                "on",
                                java.lang.constant.MethodTypeDesc.of(java.lang.constant.ConstantDescs.CD_void, mount),
                                java.lang.classfile.ClassFile.ACC_PUBLIC | java.lang.classfile.ClassFile.ACC_STATIC,
                                b -> b.return_()));
        var renamed = java.lang.classfile.ClassFile.of().parse(LegacyApi.rename(old, false, true));
        check(
                renamed.methods()
                        .getFirst()
                        .methodType()
                        .stringValue()
                        .equals("(Lorg/bukkit/event/entity/EntityMountEvent;)V"),
                "Spigot's old mount event becomes Bukkit's (Sit, Dominion)");
        check(
                org.bukkit.craftbukkit.entity.CraftEntity.class
                                .getDeclaredMethod("getPersistentDataContainer")
                                .getReturnType()
                        == org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer.class,
                "CraftEntity's container descriptor (BetterModel)");
        check(VServerExtra.class.getMethod("syncCommands") != null, "CraftServer.syncCommands (PlugManX)");
        check(
                LegacyNames.renamedId("minecraft:grass", "org/bukkit/Material").equals("minecraft:short_grass")
                        && LegacyNames.renamedId("minecraft:stone", "org/bukkit/Material")
                                .equals("minecraft:stone"),
                "WorldEdit's DataFixer renames old block ids (FAWE's minecraft:grass)");
        check(
                LegacyNames.renamedId("minecraft:cobblestone_wall[east=false,up=true,west=true]", "org/bukkit/Material")
                        .equals("minecraft:cobblestone_wall[east=none,up=true,west=low]"),
                "WorldEdit's DataFixer converts old wall sides (FAWE)");
        boolean[] none = new boolean[1];
        PaperBootstrap.withoutServer(() -> none[0] = org.bukkit.Bukkit.getServer() == null);
        check(
                none[0] && org.bukkit.Bukkit.getServer() != null,
                "bootstrappers run before the server exists (CommandAPI)");
        check(
                org.bukkit.craftbukkit.entity.CraftLivingEntity.class.isAssignableFrom(
                        Class.forName("org.bukkit.craftbukkit.entity.CraftCreature")),
                "CraftCreature loads without Mojang's classes (LagFixer)");
        // Read from the class files: their signatures name Mojang's classes, which only NMS mode has.
        check(
                declared("org.bukkit.craftbukkit.block.CraftBiome")
                        .containsAll(java.util.List.of(
                                "bukkitToMinecraft(Lorg/bukkit/block/Biome;)Lnet/minecraft/world/level/biome/Biome;",
                                "bukkitToMinecraftHolder(Lorg/bukkit/block/Biome;)Lnet/minecraft/core/Holder;",
                                "minecraftToBukkit(Lnet/minecraft/world/level/biome/Biome;)Lorg/bukkit/block/Biome;",
                                "minecraftHolderToBukkit(Lnet/minecraft/core/Holder;)Lorg/bukkit/block/Biome;")),
                "CraftBiome's conversions (FartherViewDistance, BetterView)");
        check(
                declared("org.bukkit.craftbukkit.block.data.CraftBlockData")
                        .contains(
                                "createData(Lnet/minecraft/world/level/block/state/BlockState;)Lorg/bukkit/craftbukkit/block/data/CraftBlockData;"),
                "CraftBlockData.createData(BlockState) (FartherViewDistance)");
    }

    /** The public static methods a layer class declares, as name plus descriptor. */
    private static java.util.Set<String> declared(String name) throws Exception {
        try (var in = SelfTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            return java.lang.classfile.ClassFile.of().parse(in.readAllBytes()).methods().stream()
                    .filter(m -> m.flags().has(java.lang.reflect.AccessFlag.PUBLIC)
                            && m.flags().has(java.lang.reflect.AccessFlag.STATIC))
                    .map(m -> m.methodName().stringValue() + m.methodType().stringValue())
                    .collect(java.util.stream.Collectors.toSet());
        }
    }

    /** The API gaps the plugin test found (#521) that need no server. */
    private static void apiGaps(World world) throws Exception {
        // Brigadier argument types: selectors and positions are read with Vanilla's rules. The
        // service class is generated before its first use, as Layer.load does.
        Impl.of(io.papermc.paper.command.brigadier.argument.OpenBukkitArguments.class);
        var args = io.papermc.paper.command.brigadier.argument.ArgumentTypes.class;
        check(
                io.papermc.paper.command.brigadier.argument.ArgumentTypes.players()
                                .parse(new com.mojang.brigadier.StringReader("@a[limit=2,distance=..5]"))
                        != null,
                "players selector with options");
        check(
                throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.player()
                        .parse(new com.mojang.brigadier.StringReader("@a"))),
                "player argument refuses @a");
        check(
                throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.players()
                        .parse(new com.mojang.brigadier.StringReader("@e"))),
                "players argument refuses @e");
        check(
                throwsSyntax(() -> io.papermc.paper.command.brigadier.argument.ArgumentTypes.blockPosition()
                        .parse(new com.mojang.brigadier.StringReader("~ ~1 ^"))),
                "block position refuses mixed ~ and ^");
        check(
                io.papermc.paper.command.brigadier.argument.ArgumentTypes.integerRange()
                                .parse(new com.mojang.brigadier.StringReader("1..5"))
                                .range()
                                .upperEndpoint()
                        == 5,
                "integer range " + args.getSimpleName());
        // Old enum names (LevelledMobs' EntityType.valueOf("ENDER_CRYSTAL")).
        check(
                LegacyNames.entityType("ENDER_CRYSTAL") == org.bukkit.entity.EntityType.END_CRYSTAL
                        && "END_CRYSTAL"
                                .equals(org.bukkit.Bukkit.getUnsafe()
                                        .get(org.bukkit.entity.EntityType.class, "ENDER_CRYSTAL")),
                "old EntityType names");
        // Recipes plugins add are kept (LifeStealZ, InteractionVisualizer remove theirs first).
        org.bukkit.NamespacedKey key = new org.bukkit.NamespacedKey("selftest", "recipe");
        TestRecipe recipe = new TestRecipe(key);
        check(
                !Layer.server.removeRecipe(key)
                        && Layer.server.addRecipe(recipe)
                        && Layer.server.getRecipe(key) == recipe
                        && Layer.server.removeRecipe(key)
                        && !Layer.server.hasRecipe(key),
                "recipe registry");
        boolean console = false;
        for (net.kyori.adventure.audience.Audience a : Layer.server.audiences()) {
            console |= a == Layer.server.getConsoleSender();
        }
        check(console, "server audiences include the console");
        // Worlds builds its argument types' messages through Paper's MessageComponentSerializer.
        net.kyori.adventure.text.Component text = net.kyori.adventure.text.Component.text(
                "Bad duration", net.kyori.adventure.text.format.NamedTextColor.RED);
        var messages = io.papermc.paper.command.brigadier.MessageComponentSerializer.message();
        check(
                messages.deserialize(messages.serialize(text)).equals(text)
                        && messages.serialize(text).getString().equals("Bad duration"),
                "message component serializer");
        // InvSee++ lists the saved players by PlayerDataStorage's folder, which NMS mode sets from
        // the main world's folder before the worlds load.
        check(
                Layer.server.getWorlds().isEmpty()
                        && Layer.server.getLevelDirectory().equals(java.nio.file.Path.of("world")),
                "main world folder before the worlds load");
        // The CommandAPI (Freecam) puts its topics straight into CraftBukkit's help map.
        check(
                Layer.server.getHelpMap() instanceof org.bukkit.craftbukkit.help.SimpleHelpMap map
                        && map.getClass().getSuperclass().getDeclaredField("helpTopics") != null,
                "help map is a SimpleHelpMap");
        org.bukkit.help.HelpTopic topic =
                new org.bukkit.craftbukkit.help.CustomHelpTopic("/freecam", "Camera", "Usage", "");
        Layer.server.getHelpMap().addTopic(topic);
        check(
                Layer.server.getHelpMap().getHelpTopic("/FREECAM") == topic
                        && topic.canSee(Layer.server.getConsoleSender()),
                "custom help topic");
        // WorldGuard asks who lit an exploding creeper; Vanilla does not record it.
        org.bukkit.entity.Creeper creeper = (org.bukkit.entity.Creeper)
                VEntity.create((VWorld) world, UUID.randomUUID(), org.bukkit.entity.EntityType.CREEPER);
        check(creeper.getIgniter() == null, "Creeper.getIgniter");
        batch6(world);
    }

    /** The gaps of the 300-plugin run (#548). */
    private static void batch6(World world) {
        try {
            batch6Checks(world);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void batch6Checks(World world) throws ReflectiveOperationException {
        // BentoBox and Quests name banner patterns and effects as before 1.20.5 (the registries need a server).
        check(
                "RHOMBUS".equals(LegacyNames.newName("org/bukkit/block/banner/PatternType", "RHOMBUS_MIDDLE"))
                        && "SMALL_STRIPES"
                                .equals(LegacyNames.newName("org/bukkit/block/banner/PatternType", "STRIPE_SMALL"))
                        && "JUMP_BOOST".equals(LegacyNames.newName("org/bukkit/potion/PotionEffectType", "JUMP")),
                "old PatternType and effect names");
        // DeluxeHub, Duels and ItemEdit look for Spigot's configuration class.
        check(
                Class.forName("org.spigotmc.SpigotConfig").getField("bungee").getType() == boolean.class,
                "org.spigotmc.SpigotConfig");
        // UberEnchant asks the console whether it is in a conversation.
        org.bukkit.command.ConsoleCommandSender console = Layer.server.getConsoleSender();
        String[] got = new String[1];
        org.bukkit.conversations.Conversation talk =
                new org.bukkit.conversations.Conversation(null, console, new org.bukkit.conversations.StringPrompt() {
                    @Override
                    public String getPromptText(org.bukkit.conversations.ConversationContext context) {
                        return "Name?";
                    }

                    @Override
                    public org.bukkit.conversations.Prompt acceptInput(
                            org.bukkit.conversations.ConversationContext context, String input) {
                        got[0] = input;
                        return END_OF_CONVERSATION;
                    }
                });
        check(!console.isConversing(), "console not in a conversation");
        talk.begin();
        check(console.isConversing(), "console in a conversation");
        console.acceptConversationInput("Steve");
        check("Steve".equals(got[0]) && !console.isConversing(), "conversation takes the input and ends");
        // MinerTrack calls the Folia schedulers' methods by reflection.
        check(
                java.lang.reflect.Modifier.isPublic(Layer.server
                                .getGlobalRegionScheduler()
                                .getClass()
                                .getModifiers())
                        && java.lang.reflect.Modifier.isPublic(
                                Layer.server.getAsyncScheduler().getClass().getModifiers()),
                "Folia schedulers are public classes");
        // triumph-gui (NexusAuctionHouse) reads CraftMetaItem's displayName and lore fields.
        check(
                org.bukkit.craftbukkit.inventory.CraftMetaItem.class.getDeclaredField("displayName") != null
                        && org.bukkit.craftbukkit.inventory.CraftMetaItem.class.getDeclaredField("lore") != null,
                "CraftMetaItem fields");
        // Dream Displays reads a command node's requirement directly (public in Paper's Brigadier).
        check(
                java.lang.reflect.Modifier.isPublic(com.mojang.brigadier.tree.CommandNode.class
                                .getDeclaredField("requirement")
                                .getModifiers())
                        || !(SelfTest.class.getClassLoader() instanceof org.openbukkit.boot.LayerLoader),
                "CommandNode.requirement is public in the layer");
        check(
                Layer.server.getResourcePack().isEmpty() && Layer.server.getServerResourcePack() == null,
                "no server resource pack");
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

    private record TestRecipe(org.bukkit.NamespacedKey getKey)
            implements org.bukkit.inventory.Recipe, org.bukkit.Keyed {
        @Override
        public org.bukkit.inventory.ItemStack getResult() {
            return null;
        }
    }
}
