// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.worldtrips;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entities a plugin teleports to another world ({@code wt <step>}): a pig, a chest minecart, carts and a boat with
 * riders, a stack of riders, a player's cart and a lying item, to the Nether and back, also to chunks that are not
 * loaded. {@code wt report} lists every entity of every world with its items, health, name and riders.
 */
public final class WorldTripsPlugin extends JavaPlugin implements Listener {
    static final String[] ROOTS = {"pig", "cart", "ride", "boat", "nest", "pcart", "item"};
    /** What the entities carry or drop: none of it may lie about. */
    static final Set<Material> OWN = Set.of(
            Material.DIAMOND,
            Material.DIAMOND_SWORD,
            Material.SHULKER_BOX,
            Material.BREAD,
            Material.MINECART,
            Material.CHEST_MINECART,
            Material.OAK_BOAT);

    NamespacedKey key;
    World from, nether;

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "name");
        from = Bukkit.getWorlds().get(0);
        nether = Bukkit.getWorlds().get(1);
        Bukkit.getPluginManager().registerEvents(this, this);
    }
    /** Blocks between the places near the spawn and those whose chunks are loaded only on request. */
    static final int FAR = 4000;

    Location at(World w, int i, boolean far) {
        return new Location(w, -12.5 + 4 * i + (far ? FAR : 0), 200, 4.5);
    }

    Location at(World w, int i) {
        return at(w, i, false);
    }

    <T extends Entity> T mark(T e, String n) {
        e.getPersistentDataContainer().set(key, PersistentDataType.STRING, n);
        e.setPersistent(true);
        if (e instanceof LivingEntity l) {
            l.setAI(false);
            l.setRemoveWhenFarAway(false);
        }
        getConfig().set("uuid." + n, e.getUniqueId().toString());
        return e;
    }

    String name(Entity e) {
        return e instanceof Player p
                ? p.getName()
                : e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    List<Entity> all() {
        List<Entity> l = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) l.addAll(w.getEntities());
        return l;
    }

    Entity find(String n) {
        for (Entity e : all()) if (n.equals(name(e))) return e;
        return null;
    }

    void fill(Inventory inv) {
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.editMeta(m -> {
            m.setDisplayName("Edge");
            m.addEnchant(Enchantment.SHARPNESS, 4, true);
            ((Damageable) m).setDamage(9);
        });
        inv.setItem(0, new ItemStack(Material.DIAMOND, 64));
        inv.setItem(5, sword);
        ItemStack box = new ItemStack(Material.SHULKER_BOX);
        box.editMeta(m -> {
            BlockStateMeta b = (BlockStateMeta) m;
            var s = (ShulkerBox) b.getBlockState();
            s.getInventory().setItem(3, new ItemStack(Material.DIAMOND, 7));
            b.setBlockState(s);
        });
        inv.setItem(26, box);
    }

    static String items(Inventory inv) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s == null || s.isEmpty()) continue;
            b.append(i).append(':').append(s.getType()).append('x').append(s.getAmount());
            ItemMeta m = s.getItemMeta();
            if (m.hasDisplayName()) b.append(" named ").append(m.getDisplayName());
            if (m.hasEnchants()) b.append(" sharpness ").append(m.getEnchantLevel(Enchantment.SHARPNESS));
            if (m instanceof Damageable d && d.hasDamage()) b.append(" damage ").append(d.getDamage());
            if (m instanceof BlockStateMeta block && block.getBlockState() instanceof ShulkerBox box)
                b.append(" with [").append(items(box.getInventory())).append(']');
            b.append(' ');
        }
        return b.toString().trim();
    }

    void setup() {
        for (World w : List.of(from, nether)) {
            w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++) {
                    w.getChunkAt(x, z);
                    w.setChunkForceLoaded(x, z, true);
                }
            for (int x = -16; x < 24; x++)
                for (int z = -8; z < 12; z++) {
                    w.getBlockAt(x, 199, z).setType(Material.SMOOTH_STONE);
                    w.getBlockAt(x + FAR, 199, z).setType(Material.SMOOTH_STONE);
                }
        }
        Pig pig = mark(from.spawn(at(from, 0), Pig.class), "pig");
        pig.setHealth(7);
        pig.setCustomName("Rosa");
        fill(mark(from.spawn(at(from, 1), org.bukkit.entity.minecart.StorageMinecart.class), "cart")
                .getInventory());
        Villager v = mark(from.spawn(at(from, 2), Villager.class), "villager");
        v.setProfession(Villager.Profession.FARMER);
        v.getInventory().addItem(new ItemStack(Material.BREAD, 5));
        mark(from.spawn(at(from, 2), Minecart.class), "ride").addPassenger(v);
        Entity boat = mark(from.spawn(at(from, 3), org.bukkit.entity.boat.OakBoat.class), "boat");
        Cow cow = mark(from.spawn(at(from, 3), Cow.class), "cow");
        Husk husk = mark(from.spawn(at(from, 3), Husk.class), "husk");
        husk.getEquipment().setItemInMainHand(new ItemStack(Material.DIAMOND, 3));
        husk.setAdult();
        boat.addPassenger(cow);
        boat.addPassenger(husk);
        Entity nest = mark(from.spawn(at(from, 4), Minecart.class), "nest");
        Chicken ch = mark(from.spawn(at(from, 4), Chicken.class), "chicken");
        Husk top = mark(from.spawn(at(from, 4), Husk.class), "top");
        nest.addPassenger(ch);
        ch.addPassenger(top);
        mark(from.spawn(at(from, 5), Minecart.class), "pcart");
        Item it = mark(from.dropItem(at(from, 6), new ItemStack(Material.DIAMOND, 5)), "item");
        it.setPickupDelay(32767);
        it.setUnlimitedLifetime(true);
        it.setVelocity(new org.bukkit.util.Vector());
        mark(from.spawn(new Location(from, 1.5, 200, 9.5), Sheep.class), "sheep");
        saveConfig();
    }

    void go(World to, boolean far) {
        StringBuilder b = new StringBuilder(
                "moved, target loaded " + to.isChunkLoaded(at(to, 0, far).getBlockX() >> 4, 0) + ":");
        for (int i = 0; i < ROOTS.length; i++) {
            Entity e = find(ROOTS[i]);
            b.append(' ').append(ROOTS[i]).append('=').append(e == null ? "missing" : e.teleport(at(to, i, far)));
        }
        getLogger().info(b.toString());
    }

    World sheepGoes;

    @EventHandler
    public void damaged(EntityDamageEvent e) {
        if (!"sheep".equals(name(e.getEntity())) || sheepGoes == null) return;
        World to = sheepGoes;
        sheepGoes = null;
        e.setCancelled(true);
        getLogger().info("moved in event: sheep=" + e.getEntity().teleport(new Location(to, 1.5, 200, 9.5)));
    }
    /** Keeps the far chunks of a world loaded, or lets go of them. */
    void hold(World w, boolean on) {
        for (int x = (FAR >> 4) - 1; x <= (FAR >> 4) + 1; x++)
            for (int z = -1; z <= 1; z++) {
                if (on) w.addPluginChunkTicket(x, z, this);
                else w.removePluginChunkTicket(x, z, this);
            }
    }

    /** With {@code anywhere} the lines leave out the world, for a crash after which either world is right. */
    void report(boolean anywhere) {
        Set<World> worlds = new HashSet<>();
        List<String> lines = new ArrayList<>();
        Map<UUID, Integer> seen = new HashMap<>();
        Map<String, Integer> names = new TreeMap<>();
        int loose = 0;
        for (Entity e : all()) {
            seen.merge(e.getUniqueId(), 1, Integer::sum);
            String n = name(e);
            if (n == null) {
                if (e instanceof Item i && OWN.contains(i.getItemStack().getType())) loose++;
                continue;
            }
            names.merge(n, 1, Integer::sum);
            StringBuilder b = new StringBuilder(n)
                    .append(' ')
                    .append(e.getType())
                    .append(' ')
                    .append(anywhere ? "somewhere" : e.getWorld().getEnvironment());
            if (!(e instanceof Player) && !n.equals("sheep")) worlds.add(e.getWorld());
            if (!(e instanceof Player))
                b.append(e.getLocation().getX() > FAR / 2 ? " far" : " near")
                        .append(" same-uuid ")
                        .append(e.getUniqueId().toString().equals(getConfig().getString("uuid." + n)));
            b.append(" valid ")
                    .append(e.isValid())
                    .append(" riders ")
                    .append(e.getPassengers().stream().map(this::name).toList())
                    .append(" on ")
                    .append(e.getVehicle() == null ? "-" : name(e.getVehicle()));
            if (e instanceof LivingEntity l && !(e instanceof Player))
                b.append(" health ")
                        .append(l.getHealth())
                        .append(" hand ")
                        .append(l.getEquipment().getItemInMainHand());
            if (e.getCustomName() != null) b.append(" called ").append(e.getCustomName());
            if (e instanceof Villager v)
                b.append(' ').append(v.getProfession().getKey()).append(' ').append(items(v.getInventory()));
            if (e instanceof Item i) b.append(' ').append(i.getItemStack());
            if (e instanceof Player p)
                b.append(" has ")
                        .append(items(p.getInventory()))
                        .append(" open ")
                        .append(p.getOpenInventory().getTopInventory().getType());
            else if (e instanceof InventoryHolder h && !(e instanceof Villager))
                b.append(" items ").append(items(h.getInventory()));
            lines.add(b.toString());
        }
        Collections.sort(lines);
        for (String l : lines) getLogger().info(l);
        getLogger()
                .info("doubled " + seen.values().stream().filter(c -> c > 1).count() + " names twice "
                        + names.values().stream().filter(c -> c > 1).count() + " named " + names.size()
                        + " loose items " + loose + " worlds " + worlds.size());
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        World to = a.length > 1 && a[1].equals("nether") ? nether : from;
        boolean far = a.length > 2 && a[2].equals("far");
        switch (a[0]) {
            case "setup" -> setup();
            case "sit" -> getLogger().info("sits " + find("pcart").addPassenger(Bukkit.getPlayer(a[1])));
            case "stand" -> {
                Player p = Bukkit.getPlayer(a[1]);
                p.leaveVehicle();
                p.teleport(new Location(from, 0.5, 200, 0.5));
            }
            case "open" -> {
                Player p = Bukkit.getPlayer(a[1]);
                Entity cart = find("cart");
                p.teleport(cart.getLocation().add(0, 0, -2));
                p.openInventory(((InventoryHolder) cart).getInventory());
            }
            case "go" -> go(to, far);
            case "sheep" -> {
                sheepGoes = to;
                Sheep e = (Sheep) find("sheep");
                e.setNoDamageTicks(0);
                e.damage(1);
                sheepGoes = null;
            }
            case "twice" -> {
                go(to, false);
                go(to == from ? nether : from, false);
            }
            case "many" -> {
                int[] n = {0};
                Bukkit.getScheduler()
                        .runTaskTimer(
                                this,
                                t -> {
                                    go(n[0] % 2 == 0 ? nether : from, false);
                                    if (++n[0] == 40) t.cancel();
                                },
                                1,
                                1);
            }
            case "hold" -> hold(to, true);
            case "release" -> hold(to, false);
            case "report" -> report(a.length > 1 && a[1].equals("anywhere"));
            default -> {
                return false;
            }
        }
        return true;
    }
}
