// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.event.world.AsyncStructureGenerateEvent;
import org.bukkit.event.world.AsyncStructureSpawnEvent;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.BlockTransformer;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.EntityTransformer;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Paper's {@code AsyncStructureSpawnEvent} and Bukkit's {@code AsyncStructureGenerateEvent} on the
 * server's world generation threads ({@code STRUCTURE_GENERATE}, soulshale.events 2.24): before a
 * structure places its part in a generating chunk, once per structure and chunk. A cancelled spawn
 * event leaves the part out; the block and entity transformers of the generate event go to the
 * server (soulshale.worldgen), which runs them on each block and entity the part places. The
 * handler runs outside the layer's lock, on many threads at once, and the world is not reachable
 * from there: the transformers' {@link LimitedRegion} refuses every call, block entity data a
 * block transformer returns is not placed.
 */
final class StructureEvents {
    private StructureEvents() {}

    /** {@code event::STRUCTURE_GENERATE} (soulshale.events 2.24; not in the pinned bindings). */
    static final int KIND = 0x716;

    /** Whether the server fires the structure events (soulshale.events 2.24 and soulshale.worldgen). */
    static final boolean SUPPORTED = NativeProps.hasEvents24() && !W.TABLE.equals(MemorySegment.NULL);

    /** {@code StructureGenerateEvent}: offsets of the record. */
    private static final long WORLD = 12;
    private static final long STRUCTURE = 20;
    private static final long CHUNK_X = 24;
    private static final long CHUNK_Z = 28;
    private static final long BOUNDS = 32;
    private static final long SIZE = 56;

    /** {@code StructureTransformer}: offsets of the record. */
    private static final long T_USER = 8;
    private static final long T_BLOCK = 16;
    private static final long T_ENTITY = 24;
    private static final long T_DROP = 32;
    private static final long T_SIZE = 40;

    /** {@code soulshale.worldgen} 2.0 and its {@code transform}. */
    private static final class W {
        static final MemorySegment TABLE = Native.table("soulshale.worldgen", 2, 0);
        static final MethodHandle TRANSFORM = Native.link(TABLE, 8, FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS), false);
    }

    /** The transformers handed to the server, by the {@code user} value they went with. */
    private static final Map<Long, Transformers> LIVE = new ConcurrentHashMap<>();
    private static final AtomicLong NEXT = new AtomicLong(1);

    /** Subscribes the concurrent handler; whether the server took it. */
    static boolean subscribe() {
        if (!SUPPORTED) {
            return false;
        }
        var upcall = Native.upcall(StructureEvents.class, "event", SsEvents.Fn.EventFn);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment spec = arena.allocate(SsEvents.SubscribeSpec.LAYOUT);
            MemorySegment out = arena.allocate(JAVA_LONG);
            spec.set(JAVA_INT, SsEvents.SubscribeSpec.size, (int) SsEvents.SubscribeSpec.SIZE);
            spec.set(JAVA_INT, SsEvents.SubscribeSpec.kind, KIND);
            spec.set(JAVA_INT, SsEvents.SubscribeSpec.priority, SsCore.priority.LOWEST);
            spec.set(JAVA_INT, SsEvents.SubscribeSpec.flags, SsEvents.subscribe_flag.CONCURRENT);
            spec.set(ADDRESS, SsEvents.SubscribeSpec.run, upcall);
            spec.set(ADDRESS, SsEvents.SubscribeSpec.drop, MemorySegment.NULL);
            spec.set(ADDRESS, SsEvents.SubscribeSpec.user, MemorySegment.NULL);
            return SsEvents.subscribe(Native.plugin, spec, out) == SsCore.status.OK;
        }
    }

    private static int event(MemorySegment user, MemorySegment ctx, MemorySegment header) {
        try {
            MemorySegment e = header.reinterpret(SIZE);
            VWorld world = Events.world(e, WORLD);
            String key = Api.keyName(e.get(JAVA_INT, STRUCTURE));
            Structure structure = key == null ? null : org.bukkit.Registry.STRUCTURE.get(NamespacedKey.fromString(key));
            if (world == null || structure == null) {
                return SsCore.status.OK;
            }
            int cx = e.get(JAVA_INT, CHUNK_X);
            int cz = e.get(JAVA_INT, CHUNK_Z);
            BoundingBox box = new BoundingBox(e.get(JAVA_INT, BOUNDS), e.get(JAVA_INT, BOUNDS + 4), e.get(JAVA_INT, BOUNDS + 8),
                    e.get(JAVA_INT, BOUNDS + 12) + 1, e.get(JAVA_INT, BOUNDS + 16) + 1, e.get(JAVA_INT, BOUNDS + 20) + 1);
            if (Events.listens(AsyncStructureSpawnEvent.class)) {
                AsyncStructureSpawnEvent spawn = new AsyncStructureSpawnEvent(world, structure, box.clone(), cx, cz);
                Layer.server.pluginManager.callEvent(spawn);
                if (spawn.isCancelled()) {
                    e.set(JAVA_INT, SsCore.EventHeader.cancelled, 1);
                    return SsCore.status.OK;
                }
            }
            if (Events.listens(AsyncStructureGenerateEvent.class)) {
                AsyncStructureGenerateEvent generate = new AsyncStructureGenerateEvent(world, true,
                        AsyncStructureGenerateEvent.Cause.WORLD_GENERATION, structure, box.clone(), cx, cz);
                Layer.server.pluginManager.callEvent(generate);
                List<BlockTransformer> blocks = new ArrayList<>(generate.getBlockTransformers().values());
                List<EntityTransformer> entities = new ArrayList<>(generate.getEntityTransformers().values());
                if (!blocks.isEmpty() || !entities.isEmpty()) {
                    hand(new Transformers(world, cx, cz, blocks, entities));
                }
            }
        } catch (Throwable t) {
            Native.log(SsCore.log_level.ERROR, "Structure event dispatch failed: " + Native.trace(t));
        }
        return SsCore.status.OK;
    }

    /** Gives the server the transformers of the part whose event runs on this thread. */
    private static void hand(Transformers t) throws Throwable {
        long id = NEXT.getAndIncrement();
        LIVE.put(id, t);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment spec = arena.allocate(T_SIZE, 8);
            spec.set(JAVA_INT, 0, (int) T_SIZE);
            spec.set(ADDRESS, T_USER, MemorySegment.ofAddress(id));
            spec.set(ADDRESS, T_BLOCK, t.blocks.isEmpty() ? MemorySegment.NULL : Stubs.BLOCK);
            spec.set(ADDRESS, T_ENTITY, t.entities.isEmpty() ? MemorySegment.NULL : Stubs.ENTITY);
            spec.set(ADDRESS, T_DROP, Stubs.DROP);
            if ((int) W.TRANSFORM.invokeExact(Native.plugin, spec) != SsCore.status.OK) {
                // Refused: the server keeps nothing and calls no drop.
                LIVE.remove(id);
            }
        }
    }

    /** The upcall stubs of the transformer functions. */
    private static final class Stubs {
        static final MemorySegment BLOCK = Native.upcall(StructureEvents.class, "block",
                FunctionDescriptor.of(JAVA_INT, ADDRESS, SsCore.BlockPos.LAYOUT, JAVA_INT, JAVA_INT, ADDRESS));
        static final MemorySegment ENTITY = Native.upcall(StructureEvents.class, "entity",
                FunctionDescriptor.of(JAVA_INT, ADDRESS, SsCore.Str.LAYOUT, ADDRESS, ADDRESS));
        static final MemorySegment DROP = Native.upcall(StructureEvents.class, "drop", SsCore.Fn.DropFn);
    }

    private static int block(MemorySegment user, MemorySegment pos, int current, int world, MemorySegment out) {
        try {
            Transformers t = LIVE.get(user.address());
            if (t != null) {
                out.reinterpret(4).set(JAVA_INT, 0, t.block(pos.get(JAVA_INT, SsCore.BlockPos.x),
                        pos.get(JAVA_INT, SsCore.BlockPos.y), pos.get(JAVA_INT, SsCore.BlockPos.z), current, world));
            }
        } catch (Throwable ex) {
            Native.log(SsCore.log_level.ERROR, "A structure block transformer failed: " + Native.trace(ex));
        }
        return SsCore.status.OK;
    }

    private static int entity(MemorySegment user, MemorySegment data, MemorySegment dataOut, MemorySegment keep) {
        try {
            Transformers t = LIVE.get(user.address());
            if (t != null) {
                String snbt = Events.str(data, 0);
                String changed = t.entity(snbt);
                if (changed == null) {
                    keep.reinterpret(4).set(JAVA_INT, 0, 0);
                } else if (!changed.equals(snbt)) {
                    Events.setText(dataOut, changed, SsCore.text_format.PLAIN);
                }
            }
        } catch (Throwable ex) {
            Native.log(SsCore.log_level.ERROR, "A structure entity transformer failed: " + Native.trace(ex));
        }
        return SsCore.status.OK;
    }

    private static void drop(MemorySegment user) {
        LIVE.remove(user.address());
    }

    /** The transformers of one structure part. */
    static final class Transformers {
        final VWorld world;
        final LimitedRegion region;
        final List<BlockTransformer> blocks;
        final List<EntityTransformer> entities;

        Transformers(VWorld world, int cx, int cz, List<BlockTransformer> blocks, List<EntityTransformer> entities) {
            this.world = world;
            this.region = noRegion(world, cx, cz);
            this.blocks = blocks;
            this.entities = entities;
        }

        /** The block to place at the position, as numeric state. */
        int block(int x, int y, int z, int current, int there) {
            BlockState now = chain(x, y, z, VBlockState.create(null, x, y, z, current), VBlockState.create(null, x, y, z, there));
            return now.getBlockData() instanceof VBlockData d ? d.stateId()
                    : ((VBlockData) VBlockData.parse(now.getBlockData().getAsString())).stateId();
        }

        /** The block transformers in turn on the structure's block {@code original}. */
        BlockState chain(int x, int y, int z, BlockState original, BlockState inWorld) {
            BlockTransformer.TransformationState state = new BlockTransformer.TransformationState() {
                @Override
                public BlockState getOriginal() {
                    return original.copy();
                }

                @Override
                public BlockState getWorld() {
                    return inWorld.copy();
                }
            };
            BlockState now = original.copy();
            for (BlockTransformer b : blocks) {
                BlockState next = b.transform(region, x, y, z, now, state);
                if (next != null) {
                    now = next;
                }
            }
            return now;
        }

        /** The entity's SNBT after the transformers, null when they keep it out. */
        String entity(String snbt) {
            Map<String, Object> nbt = new LinkedHashMap<>(Snbt.compound(snbt));
            String id = nbt.get("id") instanceof String s ? s : "";
            EntityType type = VEntity.typeOf(id);
            if (type == null || !(nbt.get("Pos") instanceof List<?> pos) || pos.size() != 3) {
                return snbt;
            }
            double x = ((Number) pos.get(0)).doubleValue();
            double y = ((Number) pos.get(1)).doubleValue();
            double z = ((Number) pos.get(2)).doubleValue();
            UUID uuid = UUID.randomUUID();
            Entity entity = VWorldGaps.Unspawned.create(world, type, new Location(world, x, y, z), nbt, uuid);
            String start = Snbt.write(VEntityKinds.DETACHED.get(uuid));
            boolean allowed = true;
            try {
                for (EntityTransformer t : entities) {
                    allowed = t.transform(region, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), entity, allowed);
                }
            } finally {
                nbt = VWorldGaps.Unspawned.release(entity);
            }
            if (!allowed) {
                return null;
            }
            if (nbt == null || Snbt.write(nbt).equals(start)) {
                return snbt;
            }
            nbt.put("id", id);
            return Snbt.write(nbt);
        }
    }

    /**
     * The region a transformer gets: the generating chunk cannot be reached from its thread, so
     * every read and write is refused; only its centre is known.
     */
    static LimitedRegion noRegion(VWorld world, int cx, int cz) {
        return (LimitedRegion) java.lang.reflect.Proxy.newProxyInstance(LimitedRegion.class.getClassLoader(),
                new Class<?>[] {LimitedRegion.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getCenterChunkX" -> cx;
                    case "getCenterChunkZ" -> cz;
                    case "getCenterBlockX" -> cx << 4;
                    case "getCenterBlockZ" -> cz << 4;
                    case "getBuffer" -> 0;
                    case "getWorld" -> world;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "LimitedRegion of a structure transformer";
                    default -> throw new UnsupportedOperationException(
                            "Soulshale: the region of a structure transformer cannot be read or changed (" + method.getName() + ")");
                });
    }
}
