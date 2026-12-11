// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.behave;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.boss.KeyedBossBar;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.PluginManager;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

/**
 * The test objects of the comparison and the test area: a platform of smooth stone at y 199
 * around 0/0 in the main world, the two bots on it, a chest, a sign and still mobs. {@link #reset}
 * puts all of it (and the world settings) back into the same state on every server.
 */
final class Fixture {
    static final int Y = 200;
    static final String A = "pt00000";
    static final String B = "pt00001";
    private static final UUID OFFLINE = new UUID(0x0102_0304_0506_0708L, 0x090a_0b0c_0d0e_0f10L);

    private final BehavePlugin plugin;
    private final Map<String, Class<?>> apis = new LinkedHashMap<>();
    private final Map<String, Supplier<Object>> targets = new LinkedHashMap<>();
    private final Map<String, Entity> entities = new TreeMap<>();
    private Scoreboard board;
    private BossBar bar;
    private Inventory inventory;
    private ItemStack stack;
    private ItemMeta meta;
    private Stairs stairs;
    private Merchant merchant;

    Fixture(BehavePlugin plugin) {
        this.plugin = plugin;
        add("server", Server.class, Bukkit::getServer);
        add("world", World.class, this::world);
        add("playerA", Player.class, this::a);
        add("playerB", Player.class, () -> Bukkit.getPlayerExact(B));
        add("offline", OfflinePlayer.class, () -> Bukkit.getOfflinePlayer(OFFLINE));
        add("console", ConsoleCommandSender.class, Bukkit::getConsoleSender);
        add("air", Block.class, () -> world().getBlockAt(0, Y, 0));
        add("floor", Block.class, () -> world().getBlockAt(0, Y - 1, 0));
        add("chest", Chest.class, () -> world().getBlockAt(2, Y, 2).getState() instanceof Chest c ? c : null);
        add("sign", Sign.class, () -> world().getBlockAt(-2, Y, 2).getState() instanceof Sign s ? s : null);
        add("chunk", Chunk.class, () -> world().getChunkAt(0, 0));
        add("pig", Pig.class, () -> entities.get("pig"));
        add("zombie", Zombie.class, () -> entities.get("zombie"));
        add("stand", ArmorStand.class, () -> entities.get("stand"));
        add("item", Item.class, () -> entities.get("item"));
        add("cart", RideableMinecart.class, () -> entities.get("cart"));
        add("villager", Villager.class, () -> entities.get("villager"));
        add("itemStack", ItemStack.class, () -> stack);
        add("itemMeta", ItemMeta.class, () -> meta);
        add("inventory", Inventory.class, () -> inventory);
        add("playerInventory", PlayerInventory.class, () -> a() == null ? null : a().getInventory());
        add("view", InventoryView.class, () -> a() == null ? null : a().getOpenInventory());
        add("scoreboard", Scoreboard.class, () -> board);
        add("objective", Objective.class, () -> board == null ? null : board.getObjective("bobj"));
        add("team", Team.class, () -> board == null ? null : board.getTeam("bteam"));
        add("bossBar", BossBar.class, () -> bar);
        add("border", WorldBorder.class, () -> world().getWorldBorder());
        add("pluginManager", PluginManager.class, Bukkit::getPluginManager);
        add("itemFactory", ItemFactory.class, Bukkit::getItemFactory);
        add("blockData", Stairs.class, () -> stairs);
        add("maxHealth", AttributeInstance.class, () -> a() == null ? null : a().getAttribute(Attribute.MAX_HEALTH));
        add("merchant", Merchant.class, () -> merchant);
    }

    private void add(String name, Class<?> api, Supplier<Object> s) {
        apis.put(name, api);
        targets.put(name, s);
    }

    List<String> targetNames() {
        return new ArrayList<>(targets.keySet());
    }

    Class<?> apiOf(String name) {
        return apis.get(name);
    }

    Object target(String name) {
        try {
            return targets.get(name).get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    Entity entity(String name) {
        return entities.get(name);
    }

    World world() {
        return Bukkit.getWorlds().get(0);
    }

    World nether() {
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NETHER) {
                return w;
            }
        }
        return null;
    }

    Player a() {
        return Bukkit.getPlayerExact(A);
    }

    Location at(double x, double dy, double z) {
        return new Location(world(), x, Y - 1 + dy, z);
    }

    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    /** One reset step; a failing step is logged once (the reset goes on). */
    private static void quiet(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            StackTraceElement at = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
            if (WARNED.add(String.valueOf(e) + at)) {
                BehavePlugin.INSTANCE.getLogger().warning("reset step failed: " + e + " at " + at);
            }
        }
    }

    // ------------------------------------------------------------------ reset

    /** Puts the test area, the bots, the world settings and the test objects into their start state. */
    void reset() {
        plugin.recorder.setRecording(false);
        try {
            World w = world();
            resetWorld(w);
            for (String name : List.of(A, B)) {
                Player p = Bukkit.getPlayerExact(name);
                if (p != null) {
                    resetPlayer(p, name.equals(A) ? at(0.5, 1, 0.5) : at(3.5, 1, 0.5), name.equals(A));
                }
            }
            resetBlocks(w);
            for (Entity e : w.getNearbyEntities(at(0, 1, 0), 48, 64, 48)) {
                if (!(e instanceof Player)) {
                    e.remove();
                }
            }
            entities.clear();
            spawnEntities(w);
            resetObjects();
        } finally {
            plugin.recorder.setRecording(true);
        }
    }

    private void resetWorld(World w) {
        quiet(() -> {
            for (Field f : GameRules.class.getFields()) {
                if (Modifier.isStatic(f.getModifiers()) && f.getType() == GameRule.class) {
                    try {
                        defaultRule(w, (GameRule<?>) f.get(null));
                    } catch (IllegalAccessException | RuntimeException e) {
                        plugin.getLogger().fine("game rule " + f.getName() + ": " + e);
                    }
                }
            }
        });
        quiet(() -> w.setGameRule(GameRules.ADVANCE_TIME, false));
        quiet(() -> w.setGameRule(GameRules.ADVANCE_WEATHER, false));
        quiet(() -> w.setGameRule(GameRules.SPAWN_MOBS, false));
        quiet(() -> w.setGameRule(GameRules.SPAWN_MONSTERS, false));
        quiet(() -> w.setGameRule(GameRules.SPAWN_PATROLS, false));
        quiet(() -> w.setGameRule(GameRules.SPAWN_PHANTOMS, false));
        quiet(() -> w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false));
        quiet(() -> w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0));
        quiet(() -> w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true));
        quiet(() -> w.setGameRule(GameRules.RESPAWN_RADIUS, 0));
        // Night: zombies do not burn.
        quiet(() -> w.setTime(18000));
        quiet(() -> w.setStorm(false));
        quiet(() -> w.setThundering(false));
        quiet(() -> w.setDifficulty(org.bukkit.Difficulty.NORMAL));
        quiet(() -> w.setPVP(true));
        quiet(() -> w.setSpawnLocation(at(0.5, 1, 0.5)));
        quiet(() -> w.getWorldBorder().reset());
    }

    private static <T> void defaultRule(World w, GameRule<T> rule) {
        T def = w.getGameRuleDefault(rule);
        if (def != null) {
            w.setGameRule(rule, def);
        }
    }

    private void resetPlayer(Player p, Location to, boolean op) {
        if (p.isDead()) {
            quiet(() -> p.spigot().respawn());
        }
        // The teleport first: on some servers it waits for the next tick after other changes.
        quiet(p::leaveVehicle);
        quiet(() -> {
            if (!p.teleport(to)) {
                throw new IllegalStateException("teleport of " + p.getName() + " refused");
            }
        });
        quiet(p::closeInventory);
        quiet(p::eject);
        quiet(() -> p.setGameMode(GameMode.CREATIVE));
        quiet(() -> p.setOp(op));
        quiet(() -> {
            AttributeInstance h = p.getAttribute(Attribute.MAX_HEALTH);
            if (h != null) {
                for (AttributeModifier m : new ArrayList<>(h.getModifiers())) {
                    h.removeModifier(m);
                }
                h.setBaseValue(20);
            }
        });
        quiet(() -> p.setHealth(20));
        quiet(() -> p.setFoodLevel(20));
        quiet(() -> p.setSaturation(5));
        quiet(() -> p.setExhaustion(0));
        quiet(() -> p.setFireTicks(0));
        quiet(() -> p.setFreezeTicks(0));
        quiet(() -> p.setFallDistance(0));
        quiet(() -> p.setRemainingAir(p.getMaximumAir()));
        quiet(() -> {
            for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) {
                p.removePotionEffect(e.getType());
            }
        });
        quiet(() -> p.getInventory().clear());
        quiet(() -> p.setItemOnCursor(null));
        quiet(() -> p.getInventory().setHeldItemSlot(0));
        quiet(() -> p.setLevel(0));
        quiet(() -> p.setExp(0));
        quiet(() -> p.setTotalExperience(0));
        quiet(() -> p.setAllowFlight(true));
        quiet(() -> p.setFlying(false));
        quiet(() -> p.setWalkSpeed(0.2f));
        quiet(() -> p.setFlySpeed(0.1f));
        quiet(() -> p.setInvisible(false));
        quiet(() -> p.setInvulnerable(false));
        quiet(() -> p.setGlowing(false));
        quiet(() -> p.setSilent(false));
        quiet(() -> p.setGravity(true));
        quiet(() -> p.setCollidable(true));
        quiet(() -> p.setCanPickupItems(true));
        quiet(() -> p.customName(null));
        quiet(() -> p.displayName(null));
        quiet(() -> p.playerListName(null));
        quiet(() -> p.resetPlayerTime());
        quiet(() -> p.resetPlayerWeather());
        quiet(() -> p.setSneaking(false));
        quiet(() -> p.setSprinting(false));
        quiet(() -> p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard()));
        quiet(() -> p.setNoDamageTicks(0));
        quiet(() -> p.setPortalCooldown(0));
        quiet(() -> p.setArrowsInBody(0));
        quiet(() -> p.removeMetadata("behave", plugin));
        for (Player other : Bukkit.getOnlinePlayers()) {
            quiet(() -> p.showPlayer(plugin, other));
            quiet(() -> p.showEntity(plugin, other));
        }
    }

    private static void resetBlocks(World w) {
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                w.getBlockAt(x, Y - 1, z).setType(Material.SMOOTH_STONE, false);
                for (int y = Y; y <= Y + 6; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getState() instanceof org.bukkit.inventory.InventoryHolder h) {
                        h.getInventory().clear();
                    }
                    if (!b.getType().isAir()) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
        Block chest = w.getBlockAt(2, Y, 2);
        chest.setType(Material.CHEST, false);
        if (chest.getState() instanceof Chest c) {
            c.getBlockInventory().setItem(0, new ItemStack(Material.STONE, 5));
            c.getBlockInventory().setItem(13, Fuzz.namedSword());
        }
        Block sign = w.getBlockAt(-2, Y, 2);
        sign.setType(Material.OAK_SIGN, false);
        if (sign.getState() instanceof Sign s) {
            s.getSide(org.bukkit.block.sign.Side.FRONT).line(0, Component.text("behave"));
            s.update(true, false);
        }
    }

    private void spawnEntities(World w) {
        entities.put("pig", w.spawn(at(-3.5, 1, -3.5), Pig.class, e -> {
            still(e, "bpig");
            // Its sounds are random per spawn otherwise (Vanilla's pig sound variant).
            e.setSoundVariant(Pig.SoundVariant.CLASSIC);
        }));
        // adult: Vanilla makes a spawned zombie a baby at random
        entities.put("zombie", w.spawn(at(3.5, 1, -3.5), Zombie.class, e -> {
            still(e, "bzombie");
            e.setAdult();
        }));
        entities.put("stand", w.spawn(at(0.5, 1, -4.5), ArmorStand.class, e -> e.customName(Component.text("bstand"))));
        entities.put("villager", w.spawn(at(5.5, 1, -5.5), Villager.class, e -> still(e, "bvillager")));
        entities.put(
                "cart", w.spawn(at(-5.5, 1, 0.5), RideableMinecart.class, e -> e.customName(Component.text("bcart"))));
        entities.put("item", w.dropItem(at(5.5, 1, 5.5), new ItemStack(Material.STONE, 2), e -> {
            e.setPickupDelay(Short.MAX_VALUE);
            e.setVelocity(new Vector());
        }));
    }

    private static void still(org.bukkit.entity.Mob e, String name) {
        e.setAI(false);
        e.setSilent(true);
        e.setPersistent(true);
        e.customName(Component.text(name));
    }

    private void resetObjects() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        quiet(() -> main.getObjectives().forEach(Objective::unregister));
        quiet(() -> main.getTeams().forEach(Team::unregister));
        board = Bukkit.getScoreboardManager().getNewScoreboard();
        board.registerNewObjective("bobj", Criteria.DUMMY, Component.text("Behave"));
        board.registerNewTeam("bteam").addEntry(B);
        if (bar != null) {
            quiet(bar::removeAll);
        }
        quiet(() -> {
            List<org.bukkit.NamespacedKey> keys = new ArrayList<>();
            for (Iterator<KeyedBossBar> it = Bukkit.getBossBars(); it.hasNext(); ) {
                keys.add(it.next().getKey());
            }
            keys.forEach(Bukkit::removeBossBar);
        });
        bar = Bukkit.createBossBar("Behave", BarColor.RED, BarStyle.SOLID);
        if (a() != null) {
            bar.addPlayer(a());
        }
        inventory = Bukkit.createInventory(null, 27, Component.text("Behave"));
        inventory.setItem(0, new ItemStack(Material.STONE, 3));
        inventory.setItem(4, Fuzz.namedSword());
        stack = Fuzz.namedSword();
        meta = stack.getItemMeta();
        stairs = (Stairs) Bukkit.createBlockData("minecraft:oak_stairs[facing=east]");
        merchant = Bukkit.createMerchant(Component.text("Behave"));
    }

    // ------------------------------------------------------------------ state

    /** What a scenario left behind: the bots, the test area's blocks and entities, the world. */
    Map<String, Object> state() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String name : List.of(A, B)) {
            Player p = Bukkit.getPlayerExact(name);
            out.put(name, p == null ? "offline" : player(p));
        }
        World w = world();
        List<String> blocks = new ArrayList<>();
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                for (int y = Y - 1; y <= Y + 6; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (y == Y - 1
                            ? b.getType() != Material.SMOOTH_STONE
                            : !b.getType().isAir()) {
                        blocks.add(
                                x + "," + y + "," + z + "=" + b.getBlockData().getAsString());
                    }
                }
            }
        }
        out.put("blocks", blocks);
        List<String> ents = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(at(0, 1, 0), 48, 64, 48)) {
            if (!(e instanceof Player)) {
                Location l = e.getLocation();
                // Items drop at random offsets: their kind and count only.
                String at = e instanceof Item i
                        ? "x" + i.getItemStack().getAmount()
                        : "@" + Math.round(l.getX()) + "," + Math.round(l.getY()) + "," + Math.round(l.getZ());
                ents.add(Norm.of(e)
                        + at
                        + (e.isDead() ? " dead" : "")
                        + (e instanceof org.bukkit.entity.LivingEntity le ? " hp=" + Norm.r(le.getHealth()) : ""));
            }
        }
        ents.sort(null);
        out.put("entities", ents);
        Map<String, Object> world = new LinkedHashMap<>();
        world.put("time", w.getTime());
        world.put("storm", w.hasStorm());
        world.put("thunder", w.isThundering());
        world.put("difficulty", w.getDifficulty().name());
        world.put("border", Norm.r(w.getWorldBorder().getSize()));
        out.put("world", world);
        return out;
    }

    private static Map<String, Object> player(Player p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("loc", Norm.of(p.getLocation()));
        m.put("dead", p.isDead());
        m.put("gamemode", p.getGameMode().name());
        m.put("health", Norm.r(p.getHealth()));
        m.put("food", p.getFoodLevel());
        m.put("saturation", Norm.r(p.getSaturation()));
        m.put("level", p.getLevel());
        m.put("exp", Norm.r(p.getExp()));
        m.put("flying", p.isFlying());
        m.put("op", p.isOp());
        m.put("inventory", Norm.of(p.getInventory()));
        m.put("slot", p.getInventory().getHeldItemSlot());
        m.put("cursor", Norm.of(p.getItemOnCursor()));
        m.put("open", Norm.of(p.getOpenInventory()));
        List<Object> effects = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) {
            effects.add(Norm.of(e));
        }
        effects.sort((x, y) -> String.valueOf(x).compareTo(String.valueOf(y)));
        m.put("effects", effects);
        m.put("vehicle", Norm.of(p.getVehicle()));
        m.put("fire", p.getFireTicks() > 0);
        m.put("sneaking", p.isSneaking());
        m.put("sprinting", p.isSprinting());
        return m;
    }
}
