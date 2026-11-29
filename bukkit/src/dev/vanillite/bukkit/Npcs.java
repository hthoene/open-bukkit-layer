// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * The server's NPCs (ABI 1.27, {@code npc_spawn}) for the layer's plugin adapters ({@code
 * compat/}, e.g. Citizens): spawning mobs and player NPCs a plugin controls, their profile,
 * properties, navigation and attacks, and the adapter's own entity objects for them, which the
 * layer hands out wherever the entity appears (events, lookups). Without NPCs nothing of this
 * costs anything.
 */
public final class Npcs {
    private Npcs() {}

    /** The adapters' entity objects of NPCs by UUID. */
    private static final Map<UUID, Entity> FACADES = new ConcurrentHashMap<>();

    /** Makes {@code facade} the entity object of an NPC everywhere in the layer. */
    public static void register(Entity facade) {
        FACADES.put(facade.getUniqueId(), facade);
    }

    /** Forgets the entity object of an NPC (not a newer one of the same UUID). */
    public static void unregister(Entity facade) {
        // By identity: entities are equal by UUID, and a respawned NPC has the old one's.
        FACADES.computeIfPresent(facade.getUniqueId(), (id, known) -> known == facade ? null : known);
    }

    /** Whether no newer entity object of the same UUID took this one's place. */
    public static boolean current(Entity facade) {
        Entity known = FACADES.get(facade.getUniqueId());
        return known == null || known == facade;
    }

    /** The adapter's entity object of an NPC, null for every other entity. */
    static Entity facade(UUID id) {
        return FACADES.isEmpty() ? null : FACADES.get(id);
    }

    /**
     * A new instance of an adapter's entity class (a subclass of {@link VEntity} with a {@code
     * (VWorld, UUID)} constructor) that also implements {@code api}: its methods the class does
     * not have throw, as the layer's own entities do.
     */
    public static <T extends VEntity> T create(Class<T> base, World world, UUID id, Class<?>... api) {
        try {
            Class<? extends T> c = Impl.of(base, api);
            var ctor = c.getDeclaredConstructor(VWorld.class, UUID.class);
            ctor.setAccessible(true);
            return base.cast(ctor.newInstance((VWorld) world, id));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot create " + base.getName(), e);
        }
    }

    private static int id(World world) {
        return ((VWorld) world).id;
    }

    /**
     * Spawns an NPC: {@code type} {@code minecraft:player} for a player NPC with a profile
     * ({@code name}, {@code properties} as JSON), else a living entity's type. False when the
     * server refuses it.
     */
    public static boolean spawn(Location at, UUID id, String type, String name, String properties, boolean listed,
            boolean ai) {
        var s = Native.scratch();
        MemorySegment spec = s.alloc(Abi.NpcSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, Abi.NpcSpec.size, (int) Abi.NpcSpec.SIZE);
        MemorySegment.copy(s.str(type), 0, spec, Abi.NpcSpec.entity_type, Abi.Str.SIZE);
        spec.set(JAVA_DOUBLE, Abi.NpcSpec.pos + Abi.Vec3.x, at.getX());
        spec.set(JAVA_DOUBLE, Abi.NpcSpec.pos + Abi.Vec3.y, at.getY());
        spec.set(JAVA_DOUBLE, Abi.NpcSpec.pos + Abi.Vec3.z, at.getZ());
        spec.set(JAVA_FLOAT, Abi.NpcSpec.yaw, at.getYaw());
        spec.set(JAVA_FLOAT, Abi.NpcSpec.pitch, at.getPitch());
        MemorySegment.copy(s.uuid(id), 0, spec, Abi.NpcSpec.uuid, Abi.Uuid.SIZE);
        MemorySegment.copy(s.str(name == null ? "" : name), 0, spec, Abi.NpcSpec.name, Abi.Str.SIZE);
        MemorySegment.copy(s.str(properties == null ? "" : properties), 0, spec, Abi.NpcSpec.properties, Abi.Str.SIZE);
        spec.set(JAVA_INT, Abi.NpcSpec.flags, (listed ? Abi.npc_flag.LISTED : 0) | (ai ? Abi.npc_flag.AI : 0));
        MemorySegment out = s.alloc(Abi.Uuid.SIZE);
        int status = Host.npc_spawn(Ctx.current(), id(at.getWorld()), spec, out);
        if (status != Abi.status.OK) {
            Native.log(Abi.log_level.WARN, "NPC " + type + " " + id + " not spawned (status " + status + ")");
            return false;
        }
        return true;
    }

    /** Changes a player NPC's profile; its viewers see it again. */
    public static boolean setProfile(Entity npc, String name, String properties) {
        var s = Native.scratch();
        return Host.npc_set_profile(Ctx.current(), id(npc.getWorld()), s.uuid(npc.getUniqueId()), s.str(name),
                s.str(properties == null ? "" : properties)) == Abi.status.OK;
    }

    /** A property ({@code Abi.entity_prop}) of an entity; {@code fallback} when it has none. */
    public static double get(Entity e, int prop, double fallback) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(8);
        if (Host.entity_get(Ctx.current(), id(e.getWorld()), s.uuid(e.getUniqueId()), prop, out) != Abi.status.OK) {
            return fallback;
        }
        return out.get(JAVA_DOUBLE, 0);
    }

    /** Sets a property ({@code Abi.entity_prop}) of an entity; false when the server refuses. */
    public static boolean set(Entity e, int prop, double value) {
        var s = Native.scratch();
        return Host.entity_set(Ctx.current(), id(e.getWorld()), s.uuid(e.getUniqueId()), prop, value) == Abi.status.OK;
    }

    private static MemorySegment vec(Native.Scratch s, double x, double y, double z) {
        MemorySegment v = s.alloc(Abi.Vec3.SIZE);
        v.set(JAVA_DOUBLE, Abi.Vec3.x, x);
        v.set(JAVA_DOUBLE, Abi.Vec3.y, y);
        v.set(JAVA_DOUBLE, Abi.Vec3.z, z);
        return v;
    }

    /** Lets a mob walk to a point with Vanillite's pathfinding (speed 0 stops it); false without a path. */
    public static boolean navigate(Entity mob, double x, double y, double z, double speed) {
        var s = Native.scratch();
        return Host.mob_navigate(Ctx.current(), id(mob.getWorld()), s.uuid(mob.getUniqueId()), vec(s, x, y, z), speed)
                == Abi.status.OK;
    }

    /** Lets a mob walk straight towards a point for its next AI tick. */
    public static boolean moveTo(Entity mob, double x, double y, double z, double speed) {
        var s = Native.scratch();
        return Host.mob_move_to(Ctx.current(), id(mob.getWorld()), s.uuid(mob.getUniqueId()), vec(s, x, y, z), speed)
                == Abi.status.OK;
    }

    /** Sets (null: forgets) a mob's target. */
    public static boolean target(Entity mob, Entity target) {
        var s = Native.scratch();
        return Host.mob_set_target(Ctx.current(), id(mob.getWorld()), s.uuid(mob.getUniqueId()),
                s.uuid(target == null ? new UUID(0, 0) : target.getUniqueId())) == Abi.status.OK;
    }

    /** A mob's melee attack on an entity, with the swing of its arm; whether it hit. */
    public static boolean attack(Entity mob, Entity target) {
        var s = Native.scratch();
        MemorySegment hit = s.alloc(4);
        return Host.entity_attack(Ctx.current(), id(mob.getWorld()), s.uuid(mob.getUniqueId()),
                s.uuid(target.getUniqueId()), hit) == Abi.status.OK && hit.get(JAVA_INT, 0) != 0;
    }

    /** Removes an NPC from its world. */
    public static void remove(Entity npc) {
        var s = Native.scratch();
        Host.entity_remove(Ctx.current(), id(npc.getWorld()), s.uuid(npc.getUniqueId()));
    }

    /** The UUIDs of the players that see an entity. */
    public static java.util.List<UUID> viewers(Entity e) {
        var s = Native.scratch();
        int cap = 256;
        MemorySegment out = s.alloc(Abi.Uuid.SIZE * cap);
        MemorySegment count = s.alloc(8);
        if (Host.entity_viewers(Ctx.current(), id(e.getWorld()), s.uuid(e.getUniqueId()), out, cap, count) != Abi.status.OK) {
            return java.util.List.of();
        }
        long n = Math.min(count.get(java.lang.foreign.ValueLayout.JAVA_LONG, 0), cap);
        java.util.List<UUID> ids = new java.util.ArrayList<>((int) n);
        for (long i = 0; i < n; i++) {
            ids.add(Native.uuid(out.asSlice(i * Abi.Uuid.SIZE, Abi.Uuid.SIZE)));
        }
        return ids;
    }

    /**
     * Sends a play packet (its name in this version, e.g. {@code animate}, and its fields after
     * the id) to one player; false when the packet is unknown or the player offline.
     */
    public static boolean send(UUID player, String packet, byte[] fields) {
        var s = Native.scratch();
        MemorySegment idOut = s.alloc(4);
        if (Host.packet_id(Native.plugin, Abi.packet_state.PLAY, Abi.packet_direction.CLIENTBOUND, s.str(packet), idOut)
                != Abi.status.OK) {
            return false;
        }
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream(fields.length + 5);
        writeVarInt(body, idOut.get(JAVA_INT, 0));
        body.writeBytes(fields);
        byte[] b = body.toByteArray();
        MemorySegment data = s.alloc(b.length);
        MemorySegment.copy(b, 0, data, java.lang.foreign.ValueLayout.JAVA_BYTE, 0, b.length);
        MemorySegment bytes = s.alloc(Abi.Bytes.SIZE);
        bytes.set(java.lang.foreign.ValueLayout.ADDRESS, Abi.Bytes.ptr, data);
        bytes.set(java.lang.foreign.ValueLayout.JAVA_LONG, Abi.Bytes.len, b.length);
        return Host.packet_send(Native.plugin, s.uuid(player), bytes, 0) == Abi.status.OK;
    }

    /** Appends a protocol VarInt. */
    public static void writeVarInt(java.io.ByteArrayOutputStream out, int value) {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }
}
