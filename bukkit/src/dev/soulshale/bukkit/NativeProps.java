// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsBlocks;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEntities;
import dev.soulshale.jvm.abi.SsEvents;
import dev.soulshale.jvm.abi.SsPlayers;
import dev.soulshale.jvm.abi.SsRecipes;
import dev.soulshale.jvm.abi.SsServer;
import dev.soulshale.jvm.abi.SsWorlds;
import java.lang.foreign.MemorySegment;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * The calls of the newer interface versions the remaining Paper methods use (#692): entities
 * 2.11, blocks 2.6, worlds 2.8, players 2.8, server 2.4 and recipes 2.2. A server without one
 * answers the methods that need it with an {@link UnsupportedOperationException}.
 */
final class NativeProps {
    private NativeProps() {}

    /** Which of the interface versions the server has (asked once). */
    private static final class Has {
        static final boolean ENTITIES = on(SsEntities.NAME, SsEntities.MAJOR, 11);
        static final boolean BLOCKS = on(SsBlocks.NAME, SsBlocks.MAJOR, 6);
        static final boolean BLOCKS_8 = on(SsBlocks.NAME, SsBlocks.MAJOR, 8);
        static final boolean WORLDS = on(SsWorlds.NAME, SsWorlds.MAJOR, 8);
        static final boolean PLAYERS = on(SsPlayers.NAME, SsPlayers.MAJOR, 8);
        static final boolean SERVER = on(SsServer.NAME, SsServer.MAJOR, 4);
        static final boolean RECIPES = on(SsRecipes.NAME, SsRecipes.MAJOR, 2);
        static final boolean DIFFICULTY = on(SsWorlds.NAME, SsWorlds.MAJOR, 11);
        static final boolean WEATHER_FLAGS = on(SsWorlds.NAME, SsWorlds.MAJOR, 12);
        static final boolean TNT_LIMIT = on(SsWorlds.NAME, SsWorlds.MAJOR, 13);
        static final boolean EVENT_CAUSES = on(SsEvents.NAME, SsEvents.MAJOR, 17);
        static final boolean EVENTS_18 = on(SsEvents.NAME, SsEvents.MAJOR, 18);
        static final boolean EVENTS_19 = on(SsEvents.NAME, SsEvents.MAJOR, 19);
        static final boolean EVENTS_20 = on(SsEvents.NAME, SsEvents.MAJOR, 20);
        static final boolean EVENTS_21 = on(SsEvents.NAME, SsEvents.MAJOR, 21);
        static final boolean EVENTS_22 = on(SsEvents.NAME, SsEvents.MAJOR, 22);
        static final boolean EVENTS_23 = on(SsEvents.NAME, SsEvents.MAJOR, 23);
        static final boolean EVENTS_24 = on(SsEvents.NAME, SsEvents.MAJOR, 24);

        private static boolean on(String name, int major, int minor) {
            return !Native.table(name, major, minor).equals(MemorySegment.NULL);
        }
    }

    private static void need(boolean on, String what, String version) {
        if (!on) {
            throw new UnsupportedOperationException("Soulshale: " + what + " needs a newer server (" + version + ")");
        }
    }

    static void entities(String what) {
        need(Has.ENTITIES, what, "entities 2.11");
    }

    static void blocks(String what) {
        need(Has.BLOCKS, what, "blocks 2.6");
    }

    /**
     * The set mode bit that removes a replaced block entity without drops as Bukkit's
     * {@code Block.setType} (blocks 2.8); 0 on older servers, which drop as Vanilla.
     */
    static int skipBlockEntityDrops() {
        return Has.BLOCKS_8 ? SsBlocks.set_mode.SKIP_BLOCK_ENTITY_DROPS : 0;
    }

    static boolean hasBlocks() {
        return Has.BLOCKS;
    }

    static void worlds(String what) {
        need(Has.WORLDS, what, "worlds 2.8");
    }

    /** Whether the server has the world difficulty property (worlds 2.11). */
    static boolean hasDifficulty() {
        return Has.DIFFICULTY;
    }

    /** Whether the server has the rain and thunder flags as world properties (worlds 2.12). */
    static boolean hasWeatherFlags() {
        return Has.WEATHER_FLAGS;
    }

    /** Whether the server has the TNT limit as a world property (worlds 2.13). */
    static boolean hasTntLimit() {
        return Has.TNT_LIMIT;
    }

    /** Whether weather and difficulty events carry their cause (events 2.17). */
    static boolean hasEventCauses() {
        return Has.EVENT_CAUSES;
    }

    /**
     * Whether login events carry the handshake's host, advancement events their announcement and
     * regeneration events the fast flag (events 2.18).
     */
    static boolean hasEvents18() {
        return Has.EVENTS_18;
    }

    /** Events 2.19: the experience pickup reads its cooldown back ({@code PlayerExpCooldownChangeEvent}). */
    static boolean hasEvents19() {
        return Has.EVENTS_19;
    }

    /** Events 2.20: a knockback's strength after the knockback resistance and its velocity before it. */
    static boolean hasEvents20() {
        return Has.EVENTS_20;
    }

    /** Events 2.21: the damage event reports the enchantments' damage protection. */
    static boolean hasEvents21() {
        return Has.EVENTS_21;
    }

    /** Events 2.22: the enderman's stare check, the riptide spin's hit and a block acting on an entity inside it. */
    static boolean hasEvents22() {
        return Has.EVENTS_22;
    }

    /** Events 2.23: the slime pathfinder events and the players' natural spawn radius. */
    static boolean hasEvents23() {
        return Has.EVENTS_23;
    }

    /** Events 2.24: {@code STRUCTURE_GENERATE} on the generator threads, inside-block events of every block. */
    static boolean hasEvents24() {
        return Has.EVENTS_24;
    }

    static void players(String what) {
        need(Has.PLAYERS, what, "players 2.8");
    }

    static boolean hasPlayers() {
        return Has.PLAYERS;
    }

    static void server(String what) {
        need(Has.SERVER, what, "server 2.4");
    }

    static void recipes(String what) {
        need(Has.RECIPES, what, "recipes 2.2");
    }

    // ----- Values

    static MemorySegment flag(boolean v) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.Value.SIZE);
        rec.fill((byte) 0);
        rec.set(JAVA_INT, SsCore.Value.tag, SsCore.value_tag.BOOL);
        rec.set(JAVA_LONG, SsCore.Value.i, v ? 1 : 0);
        return rec;
    }

    static MemorySegment integer(long v) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.Value.SIZE);
        rec.fill((byte) 0);
        rec.set(JAVA_INT, SsCore.Value.tag, SsCore.value_tag.INT);
        rec.set(JAVA_LONG, SsCore.Value.i, v);
        rec.set(JAVA_DOUBLE, SsCore.Value.f, v);
        return rec;
    }

    static MemorySegment real(double v) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.Value.SIZE);
        rec.fill((byte) 0);
        rec.set(JAVA_INT, SsCore.Value.tag, SsCore.value_tag.FLOAT);
        rec.set(JAVA_DOUBLE, SsCore.Value.f, v);
        return rec;
    }

    static MemorySegment uuid(UUID id) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.Value.SIZE);
        rec.fill((byte) 0);
        rec.set(JAVA_INT, SsCore.Value.tag, SsCore.value_tag.UUID);
        if (id != null) {
            MemorySegment.copy(Native.scratchKept().uuid(id), 0, rec, SsCore.Value.uuid, SsCore.Uuid.SIZE);
        }
        return rec;
    }

    /** The UUID of a {@code Value}; null for the nil UUID. */
    static UUID uuidOf(MemorySegment v) {
        UUID id = Native.uuid(v.asSlice(SsCore.Value.uuid, SsCore.Uuid.SIZE));
        return id.getMostSignificantBits() == 0 && id.getLeastSignificantBits() == 0 ? null : id;
    }

    // ----- Entities

    /** An action record with the action's text ({@code ActionSpec.data}). */
    private static MemorySegment spec(Native.Scratch s, int action, long arg, UUID target, String data) {
        MemorySegment spec = s.alloc(SsEntities.ActionSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SsEntities.ActionSpec.size, (int) SsEntities.ActionSpec.SIZE);
        spec.set(JAVA_INT, SsEntities.ActionSpec.action, action);
        spec.set(JAVA_LONG, SsEntities.ActionSpec.arg, arg);
        if (target != null) {
            MemorySegment.copy(s.uuid(target), 0, spec, SsEntities.ActionSpec.target, SsCore.Uuid.SIZE);
        }
        if (data != null) {
            MemorySegment.copy(s.str(data), 0, spec, SsEntities.ActionSpec.data, SsCore.Str.SIZE);
        }
        return spec;
    }

    /** Runs an action of entities 2.11; the {@code Value} it wrote. */
    static MemorySegment act(Entity e, int action, long arg, UUID target, String data, String what) {
        entities(what);
        var s = Native.scratch();
        MemorySegment spec = spec(s, action, arg, target, data);
        MemorySegment out = s.alloc(SsCore.Value.SIZE);
        int status = SsEntities.act(Ctx.current(), s.uuid(e.getUniqueId()), spec, out);
        if (status == SsCore.status.INVALID_ARGUMENT) {
            throw new IllegalArgumentException(what + ": not possible for this entity or argument");
        }
        Ctx.check(status, what);
        return out;
    }

    static long actInt(Entity e, int action, long arg, String what) {
        return act(e, action, arg, null, null, what).get(JAVA_LONG, SsCore.Value.i);
    }

    /** Runs a text action of entities 2.11 ({@code act_text}). */
    static String actText(Entity e, int action, String what) {
        return actText(e, action, 0, what);
    }

    /** Runs a text action with an argument ({@code act_text}). */
    static String actText(Entity e, int action, long arg, String what) {
        entities(what);
        var s = Native.scratch();
        MemorySegment spec = spec(s, action, arg, null, null);
        MemorySegment id = s.uuid(e.getUniqueId());
        int[] status = {0};
        String text = Native.readString(buf -> status[0] = SsEntities.act_text(Ctx.current(), id, spec, buf));
        if (text == null) {
            Ctx.check(status[0], what);
        }
        return text == null ? "" : text;
    }

    static double prop(Entity e, int prop, String what) {
        entities(what);
        return Api.number(VEntityGameActs.value(e, prop, what));
    }

    static void setProp(Entity e, int prop, long value, String what) {
        entities(what);
        VEntityGameActs.set(e, prop, integer(value), what);
    }

    // ----- Blocks

    /** A block property ({@code blocks.prop}) as a {@code Value}; null where the block has none. */
    private static MemorySegment blockValue(World world, int x, int y, int z, int prop, String what) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SsCore.Value.SIZE);
        int status = SsBlocks.prop(Ctx.current(), s.world(Api.handle(((VWorld) world).id)), s.pos(x, y, z), prop, out);
        if (status == SsCore.status.NOT_FOUND || status == SsCore.status.INVALID_ARGUMENT) {
            return null;
        }
        Ctx.check(status, what);
        return out;
    }

    /** A number property of a block; {@code fallback} where the block has none. */
    static double blockNumber(World world, int x, int y, int z, int prop, double fallback, String what) {
        blocks(what);
        if (Ctx.asyncTask()) {
            return Layer.server.scheduler.onWorldAndWait(((VWorld) world).id,
                    () -> blockNumber(world, x, y, z, prop, fallback, what));
        }
        MemorySegment v = blockValue(world, x, y, z, prop, what);
        return v == null ? fallback : Api.number(v);
    }

    /** A UUID property of a block; null where it has none. */
    static UUID blockUuid(World world, int x, int y, int z, int prop, String what) {
        blocks(what);
        if (Ctx.asyncTask()) {
            return Layer.server.scheduler.onWorldAndWait(((VWorld) world).id, () -> blockUuid(world, x, y, z, prop, what));
        }
        MemorySegment v = blockValue(world, x, y, z, prop, what);
        return v == null ? null : uuidOf(v);
    }

    /** Sets a block property; queued for the world's next tick from an event fired while it ticks. */
    static boolean setBlock(World world, int x, int y, int z, int prop, Supplier<MemorySegment> value, String what) {
        blocks(what);
        int status = setBlockNow(world, x, y, z, prop, value);
        if (status == SsCore.status.WRONG_OWNER && Ctx.asyncTask()) {
            return Layer.server.scheduler.onWorldAndWait(((VWorld) world).id,
                    () -> setBlock(world, x, y, z, prop, value, what));
        }
        if (status == SsCore.status.NOT_FOUND || status == SsCore.status.INVALID_ARGUMENT) {
            return false;
        }
        if (NativeAccess.defer(world, status, () -> setBlockNow(world, x, y, z, prop, value))) {
            return true;
        }
        Ctx.check(status, what);
        return true;
    }

    private static int setBlockNow(World world, int x, int y, int z, int prop, Supplier<MemorySegment> value) {
        var s = Native.scratch();
        MemorySegment handle = s.world(Api.handle(((VWorld) world).id));
        MemorySegment pos = s.pos(x, y, z);
        return SsBlocks.set_prop(Ctx.current(), handle, pos, prop, value.get());
    }

    // ----- Worlds

    static double worldNumber(World world, int prop, String what) {
        worlds(what);
        if (Ctx.asyncTask()) {
            return Layer.server.scheduler.onWorldAndWait(((VWorld) world).id, () -> worldNumber(world, prop, what));
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(SsCore.Value.SIZE);
        Ctx.check(SsWorlds.prop(Ctx.current(), s.world(Api.handle(((VWorld) world).id)), prop, out), what);
        return Api.number(out);
    }

    static void setWorld(World world, int prop, Supplier<MemorySegment> value, String what) {
        worlds(what);
        int status = setWorldNow(world, prop, value);
        if (status == SsCore.status.WRONG_OWNER && Ctx.asyncTask()) {
            Layer.server.scheduler.onWorldAndWait(((VWorld) world).id, () -> {
                setWorld(world, prop, value, what);
                return null;
            });
            return;
        }
        if (!NativeAccess.defer(world, status, () -> setWorldNow(world, prop, value))) {
            Ctx.check(status, what);
        }
    }

    private static int setWorldNow(World world, int prop, Supplier<MemorySegment> value) {
        var s = Native.scratch();
        MemorySegment handle = s.world(Api.handle(((VWorld) world).id));
        return SsWorlds.set_prop(Ctx.current(), handle, prop, value.get());
    }
}
