// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.event.entity.EntityLandEvent;
import java.lang.foreign.MemorySegment;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityPoseChangeEvent;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.abi.SoulEvents;

/**
 * Native events 1.11 → Paper events: attack cooldown resets, landings and pose changes (gameplay
 * actions), and Paper's {@code PlayerLaunchProjectileEvent} of a projectile thrown from an item.
 */
final class PaperEvents {
    private PaperEvents() {}

    /** The gameplay actions of 2.11 (the bindings of an older server lack them). */
    static final int ATTACK_COOLDOWN_RESET = 36;

    static final int ENTITY_LAND = 37;
    static final int POSE_CHANGE = 38;

    /** {@code menu_flag.CLIENT} of 2.11: the player closed the menu itself. */
    static final int MENU_CLIENT = 2;

    /** The items whose use throws a projectile ({@code PLAYER_LAUNCH_PROJECTILE}). */
    private static final Set<Material> THROWN = Set.of(
            Material.SNOWBALL,
            Material.EGG,
            Material.BLUE_EGG,
            Material.BROWN_EGG,
            Material.EXPERIENCE_BOTTLE,
            Material.ENDER_PEARL,
            Material.WIND_CHARGE,
            Material.ENDER_EYE,
            Material.SPLASH_POTION,
            Material.LINGERING_POTION,
            Material.TRIDENT);

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        for (Class<? extends Event> c : List.<Class<? extends Event>>of(
                PlayerAttackEntityCooldownResetEvent.class, EntityLandEvent.class, EntityPoseChangeEvent.class)) {
            m.put(c, SoulEvents.event.GAMEPLAY_ACTION);
        }
        m.put(PlayerLaunchProjectileEvent.class, SoulEvents.event.PROJECTILE_LAUNCH);
        m.put(BlockDropItemEvent.class, SoulEvents.event.BLOCK_DROP);
    }

    /**
     * {@code BLOCK_DROP} of a block a player broke → {@code BlockDropItemEvent}. The drops are
     * not item entities yet: the event gets stand-ins whose stacks the listeners may change or
     * remove; what is left drops.
     */
    static Events.State blockDrop(MemorySegment e) {
        VWorld w = Events.world(e, SoulEvents.BlockDropEvent.world);
        Player player = Layer.server.players.get(Events.uuid(e, SoulEvents.BlockDropEvent.player));
        int[] p = WorldEvents.pos(e, SoulEvents.BlockDropEvent.pos);
        if (w != null && !BREAK_EXPERIENCE.isEmpty()) {
            Integer xp = BREAK_EXPERIENCE.remove(w.getBlockAt(p[0], p[1], p[2]));
            if (xp != null) {
                e.set(JAVA_INT, SoulEvents.BlockDropEvent.experience, Math.max(0, xp));
            }
        }
        if (w != null && !NO_DROPS.isEmpty() && NO_DROPS.remove(w.getBlockAt(p[0], p[1], p[2]))) {
            WorldEvents.setStacks(e.get(ADDRESS, SoulEvents.BlockDropEvent.drops_out), List.of());
            return null;
        }
        if (w == null || player == null || !Events.listens(BlockDropItemEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, p);
        BlockState state = VBlockState.create(w, p[0], p[1], p[2], e.get(JAVA_INT, SoulEvents.BlockDropEvent.state));
        Location at = new Location(w, p[0] + 0.5, p[1] + 0.5, p[2] + 0.5);
        List<ItemStack> stacks = WorldEvents.stacks(e, SoulEvents.BlockDropEvent.drops);
        List<Item> items = new ArrayList<>();
        for (ItemStack s : stacks) {
            items.add(droppedItem(w, at, s));
        }
        List<Item> before = List.copyOf(items);
        BlockDropItemEvent event = new BlockDropItemEvent(block, state, player, items);
        return EventStates.Fire.of(e, event, () -> {
            List<ItemStack> now = new ArrayList<>();
            for (Item i : event.getItems()) {
                now.add(i.getItemStack());
            }
            if (!event.getItems().equals(before) || !now.equals(stacks)) {
                WorldEvents.setStacks(e.get(ADDRESS, SoulEvents.BlockDropEvent.drops_out), now);
            }
        });
    }

    /**
     * The experience {@code BlockBreakEvent} listeners set (Paper's {@code setExpToDrop}), until
     * the block's {@code BLOCK_DROP} drops it in its place: per block, as one break follows the other.
     */
    private static final java.util.Map<Block, Integer> BREAK_EXPERIENCE =
            new java.util.concurrent.ConcurrentHashMap<>();

    static void breakExperience(Block block, int experience) {
        BREAK_EXPERIENCE.put(block, experience);
    }

    /** The blocks whose {@code BlockBreakEvent} turned their drops off, until their {@code BLOCK_DROP}. */
    private static final java.util.Set<Block> NO_DROPS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static void noDrops(Block block) {
        NO_DROPS.add(block);
    }

    /** A stand-in for an item entity that does not exist yet: its stack, type, world and place. */
    private static Item droppedItem(VWorld w, Location at, ItemStack stack) {
        ItemStack[] held = {stack.clone()};
        UUID id = UUID.randomUUID();
        return (Item) Proxy.newProxyInstance(
                Item.class.getClassLoader(), new Class<?>[] {Item.class}, (proxy, m, args) -> switch (m.getName()) {
                    case "getItemStack" -> held[0];
                    case "setItemStack" -> {
                        held[0] = args[0] == null ? ItemStack.empty() : ((ItemStack) args[0]).clone();
                        yield null;
                    }
                    case "getType" -> EntityType.ITEM;
                    case "getWorld" -> w;
                    case "getLocation" -> {
                        if (args != null && args.length == 1 && args[0] instanceof Location l) {
                            l.setWorld(w);
                            l.set(at.getX(), at.getY(), at.getZ());
                            yield l;
                        }
                        yield at.clone();
                    }
                    case "getUniqueId" -> id;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "CraftItem{" + held[0] + "}";
                    default -> zero(m.getReturnType());
                });
    }

    /** The default answer of a stand-in's other methods: null, false or zero. */
    private static Object zero(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        return type == char.class
                ? (Object) (char) 0
                : switch (type.getName()) {
                    case "byte" -> (byte) 0;
                    case "short" -> (short) 0;
                    case "int" -> 0;
                    case "long" -> 0L;
                    case "float" -> 0f;
                    default -> 0d;
                };
    }

    static Events.State action(int action, ActionEvents.A a) {
        return switch (action) {
            case ATTACK_COOLDOWN_RESET -> {
                if (!Events.listens(PlayerAttackEntityCooldownResetEvent.class)
                        || !(a.entity() instanceof Player p)
                        || a.other() == null) {
                    yield null;
                }
                yield EventStates.Fire.of(
                        a.e(), new PlayerAttackEntityCooldownResetEvent(p, a.other(), (float) a.amount()));
            }
            case ENTITY_LAND -> {
                if (!Events.listens(EntityLandEvent.class)) {
                    yield null;
                }
                EntityLandEvent ev = new EntityLandEvent(a.entity(), a.block(), a.amount());
                yield EventStates.Fire.of(a.e(), ev, () -> a.amount(ev.getFallDistance()));
            }
            case POSE_CHANGE -> {
                Pose[] poses = Pose.values();
                int v = a.value();
                if (!Events.listens(EntityPoseChangeEvent.class) || v < 0 || v >= poses.length) {
                    yield null;
                }
                yield EventStates.Fire.of(a.e(), new EntityPoseChangeEvent(a.entity(), poses[v]));
            }
            default -> null;
        };
    }

    /**
     * {@code PLAYER_LAUNCH_PROJECTILE}: the player is about to throw from the stack in its hand;
     * the stack is kept for the {@code PlayerLaunchProjectileEvent} of the projectile's launch.
     */
    static Events.State aboutToLaunch(VPlayer p) {
        if (p == null || !Events.listens(PlayerLaunchProjectileEvent.class)) {
            return null;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack stack =
                THROWN.contains(main.getType()) ? main : p.getInventory().getItemInOffHand();
        p.launchStack = stack.clone();
        return null;
    }

    /** The {@code PlayerLaunchProjectileEvent} before the launch of {@code projectile} thrown by {@code shooter}; null for none. */
    static Event launched(Entity projectile, Entity shooter) {
        if (!(shooter instanceof VPlayer p) || p.launchStack == null || !(projectile instanceof Projectile thrown)) {
            return null;
        }
        ItemStack stack = p.launchStack;
        p.launchStack = null;
        return Events.listens(PlayerLaunchProjectileEvent.class)
                ? new PlayerLaunchProjectileEvent(p, stack, thrown)
                : null;
    }
}
