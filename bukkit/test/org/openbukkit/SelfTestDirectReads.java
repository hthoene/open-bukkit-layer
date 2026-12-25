// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.*;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Pig;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulEntities;
import org.openbukkit.abi.SoulServer;
import org.openbukkit.jvm.Native;

/**
 * Values the server has at hand are read from it alone: the host of this test has the properties of
 * entities and the pause of the empty server, and no saved data of an entity.
 */
final class SelfTestDirectReads {
    private SelfTestDirectReads() {}

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static final Arena ARENA = Arena.global();
    private static final UUID HOLDER = new UUID(1, 2);
    private static MemorySegment entities;
    private static MemorySegment server;
    private static int pause = 60;
    private static UUID leash = new UUID(0, 0);
    private static long pose;
    private static long age;

    @SuppressWarnings("unused")
    private static MemorySegment find(int plugin, MemorySegment name, short major, short minor, MemorySegment found) {
        String n = Native.string(name);
        MemorySegment t = n.equals(SoulEntities.NAME) ? entities : n.equals(SoulServer.NAME) ? server : null;
        if (t == null) return MemorySegment.NULL;
        found.reinterpret(2).set(JAVA_SHORT, 0, (short) 99);
        return t;
    }

    @SuppressWarnings("unused")
    private static int lastError(MemorySegment out) {
        return SoulCore.STATUS_ERROR;
    }

    @SuppressWarnings("unused")
    private static void log(int plugin, int level, MemorySegment text) {}

    @SuppressWarnings("unused")
    private static int pauseWhenEmpty(int plugin, MemorySegment out) {
        out.reinterpret(4).set(JAVA_INT, 0, pause);
        return SoulCore.STATUS_OK;
    }

    @SuppressWarnings("unused")
    private static int get(MemorySegment ctx, MemorySegment entity, int prop, MemorySegment out) {
        MemorySegment v = out.reinterpret(SoulCore.Value.SIZE);
        if (prop == SoulEntities.PROP_LEASH_HOLDER) {
            v.set(JAVA_INT, SoulCore.Value.tag, SoulCore.VALUE_TAG_UUID);
            v.asSlice(SoulCore.Value.uuid, SoulCore.Uuid.SIZE)
                    .copyFrom(Native.scratchKept().uuid(leash));
            return SoulCore.STATUS_OK;
        }
        long value = prop == SoulEntities.PROP_POSE ? pose : prop == SoulEntities.PROP_AGE ? age : 0;
        v.set(JAVA_INT, SoulCore.Value.tag, SoulCore.VALUE_TAG_INT);
        v.set(JAVA_LONG, SoulCore.Value.i, value);
        v.set(JAVA_DOUBLE, SoulCore.Value.f, value);
        return SoulCore.STATUS_OK;
    }

    private static MemorySegment stub(String method, FunctionDescriptor type) {
        return Native.upcall(SelfTestDirectReads.class, method, type);
    }

    private static void put(MemorySegment table, long offset, MemorySegment function) {
        // abi-literal: this test's host makes the tables, the bindings have no constants for their functions
        table.set(ADDRESS, offset, function);
    }

    private static MemorySegment table() {
        MemorySegment t = ARENA.allocate(1024, 8);
        t.set(JAVA_INT, 0, 1024);
        return t;
    }

    private static void host() {
        entities = table();
        put(
                entities,
                72,
                stub("get", FunctionDescriptor.of(JAVA_INT, ADDRESS, SoulCore.Uuid.LAYOUT, JAVA_INT, ADDRESS)));
        server = table();
        put(server, 344, stub("pauseWhenEmpty", FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS)));
        MemorySegment root = ARENA.allocate(SoulCore.HostRoot.SIZE, 8);
        root.set(
                ADDRESS,
                SoulCore.HostRoot.interface_,
                stub(
                        "find",
                        FunctionDescriptor.of(
                                ADDRESS, JAVA_INT, SoulCore.Str.LAYOUT, JAVA_SHORT, JAVA_SHORT, ADDRESS)));
        root.set(
                ADDRESS,
                SoulCore.HostRoot.log,
                stub("log", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, SoulCore.Str.LAYOUT)));
        root.set(ADDRESS, SoulCore.HostRoot.last_error, stub("lastError", FunctionDescriptor.of(JAVA_INT, ADDRESS)));
        Native.host = root;
    }

    public static void main(String[] args) throws Throwable {
        Layer.server = Impl.create(org.bukkit.craftbukkit.CraftServerBase.class);
        org.bukkit.Bukkit.setServer(Layer.server);
        Layer.server.init(new File("."));
        Api.publishWorlds(new long[] {0L});
        VWorld world = (VWorld) VWorld.NEW.invokeExact(0L, "minecraft:overworld", "world");
        Layer.server.worlds = List.of(world);
        VPlayer player = VPlayer.create(world, new UUID(5, 6), "Awake");
        host();
        Ctx.set(ARENA.allocate(8));

        check(Layer.server.getPauseWhenEmptyTime() == 60, "the pause of the empty server");
        pause = 5; // a native plugin
        check(Layer.server.getPauseWhenEmptyTime() == 5, "the pause a native plugin set");

        VEntity pig = (VEntity) VEntity.create(world, new UUID(3, 4), EntityType.PIG);
        pig.watched = true;
        check(((Pig) pig).isAdult() && !pig.isLeashed(), "a grown pig without a lead");
        check(SelfTest.refuses(pig::getLeashHolder, IllegalStateException.class), "no holder without a lead");
        age = -5;
        leash = HOLDER;
        check(!((Pig) pig).isAdult() && pig.isLeashed(), "a leashed piglet");
        Layer.server.players.put(player.getUniqueId(), player);
        check(!player.isSleeping(), "a player who stands is not asleep");
        pose = org.bukkit.entity.Pose.SLEEPING.ordinal();
        boolean asked = false;
        try {
            player.isSleeping();
        } catch (RuntimeException | LinkageError e) {
            asked = true; // this host has no saved data
        }
        check(asked, "a player in the pose of a sleeper is asked for the bed");
    }
}
