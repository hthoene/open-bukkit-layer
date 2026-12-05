// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** A world's border, read from the server on every call and changed as {@code /worldborder} changes it. */
public abstract class VWorldBorder implements WorldBorder {
    private static final MethodHandle NEW = Impl.constructor(VWorldBorder.class, VWorld.class);

    private final VWorld world;

    protected VWorldBorder(VWorld world) {
        this.world = world;
    }

    static WorldBorder create(VWorld world) {
        try {
            return (VWorldBorder) NEW.invokeExact(world);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** The last border read in a callback, for reads from other threads (Paper allows them). */
    private volatile byte[] last;

    private MemorySegment read() {
        var s = Native.scratch();
        MemorySegment info = s.alloc(SsWorlds.BorderInfo.SIZE);
        if (Ctx.current().equals(MemorySegment.NULL)) {
            byte[] b = last != null ? last : readOnMain();
            MemorySegment.copy(b, 0, info, java.lang.foreign.ValueLayout.JAVA_BYTE, 0, b.length);
            return info;
        }
        info.set(JAVA_INT, SsWorlds.BorderInfo.size, (int) SsWorlds.BorderInfo.SIZE);
        Ctx.check(SsWorlds.border(Ctx.current(), Api.world(world.id), info), "WorldBorder");
        last = info.toArray(java.lang.foreign.ValueLayout.JAVA_BYTE);
        return info;
    }

    /** Reads the border on the world's owner for a thread outside the callbacks, waiting for it. */
    private byte[] readOnMain() {
        var future = new java.util.concurrent.CompletableFuture<byte[]>();
        Layer.server.scheduler.onWorld(world.id, () -> {
            try {
                read();
                future.complete(last);
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        try {
            return future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("WorldBorder: interrupted", e);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException("WorldBorder: not readable from this thread", e);
        }
    }

    @Override
    public World getWorld() {
        return world;
    }

    @Override
    public double getSize() {
        return read().get(JAVA_DOUBLE, SsWorlds.BorderInfo.diameter);
    }

    @Override
    public Location getCenter() {
        MemorySegment info = read();
        return new Location(world, info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_x), 0,
                info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_z));
    }

    @Override
    public double getDamageBuffer() {
        return read().get(JAVA_DOUBLE, SsWorlds.BorderInfo.safe_zone);
    }

    @Override
    public double getDamageAmount() {
        return read().get(JAVA_DOUBLE, SsWorlds.BorderInfo.damage_per_block);
    }

    @Override
    public int getWarningDistance() {
        return read().get(JAVA_INT, SsWorlds.BorderInfo.warning_blocks);
    }

    @Override
    public int getWarningTimeTicks() {
        return read().get(JAVA_INT, SsWorlds.BorderInfo.warning_time) * 20;
    }

    @Override
    public int getWarningTime() {
        return read().get(JAVA_INT, SsWorlds.BorderInfo.warning_time);
    }

    @Override
    public boolean isInside(Location location) {
        MemorySegment info = read();
        double half = info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.diameter) / 2;
        double cx = info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_x);
        double cz = info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_z);
        // WorldBorder.isWithinBounds: min inclusive, max exclusive.
        return location.getWorld() == world
                && location.getX() >= cx - half && location.getX() < cx + half
                && location.getZ() >= cz - half && location.getZ() < cz + half;
    }

    // ----- Changes: the border as it is with one part changed, set at once.

    /** Changes the border (on the world's owner): the current values, changed by {@code change}, set at once. */
    private void change(java.util.function.Consumer<MemorySegment> change) {
        MemorySegment info = read();
        MemorySegment next = Native.scratch().alloc(SsWorlds.BorderInfo.SIZE);
        MemorySegment.copy(info, 0, next, 0, SsWorlds.BorderInfo.SIZE);
        next.set(JAVA_INT, SsWorlds.BorderInfo.size, (int) SsWorlds.BorderInfo.SIZE);
        change.accept(next);
        int status = SsWorlds.set_border(Ctx.current(), Api.world(world.id), next);
        if (status == SsCore.status.INVALID_ARGUMENT) {
            throw new IllegalArgumentException("WorldBorder: a value is outside the border's limits");
        }
        Ctx.check(status, "WorldBorder");
        last = null;
    }

    /** A size that stays (no movement). */
    private static void fixedSize(MemorySegment info, double size) {
        info.set(JAVA_DOUBLE, SsWorlds.BorderInfo.diameter, size);
        info.set(JAVA_DOUBLE, SsWorlds.BorderInfo.target, size);
        info.set(java.lang.foreign.ValueLayout.JAVA_LONG, SsWorlds.BorderInfo.lerp_ticks, 0L);
    }

    @Override
    public void setSize(double size) {
        checkSize(size);
        change(i -> fixedSize(i, size));
    }

    /** Moves the border from its current size to {@code size} over {@code ticks} ticks. */
    @Override
    public void changeSize(double size, long ticks) {
        checkSize(size);
        if (ticks < 0) {
            throw new IllegalArgumentException("Ticks must not be negative");
        }
        if (ticks == 0) {
            setSize(size);
            return;
        }
        change(i -> {
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.target, size);
            i.set(java.lang.foreign.ValueLayout.JAVA_LONG, SsWorlds.BorderInfo.lerp_ticks, ticks);
        });
    }

    private static void checkSize(double size) {
        if (!(size >= 1 && size <= 5.9999968E7)) {
            throw new IllegalArgumentException("The border's size must be between 1 and 59999968 (" + size + ")");
        }
    }

    @Override
    public void setCenter(double x, double z) {
        if (Math.abs(x) > 2.9999984E7 || Math.abs(z) > 2.9999984E7) {
            throw new IllegalArgumentException("The border's center must be within 29999984 blocks");
        }
        change(i -> {
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.center_x, x);
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.center_z, z);
        });
    }

    @Override
    public void setCenter(Location location) {
        setCenter(location.getX(), location.getZ());
    }

    @Override
    public void setDamageBuffer(double blocks) {
        change(i -> i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.safe_zone, blocks));
    }

    @Override
    public void setDamageAmount(double damage) {
        change(i -> i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.damage_per_block, damage));
    }

    @Override
    public void setWarningDistance(int distance) {
        change(i -> i.set(JAVA_INT, SsWorlds.BorderInfo.warning_blocks, distance));
    }

    /** The warning time; the server keeps whole seconds. */
    @Override
    public void setWarningTimeTicks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("warning time ticks cannot be lower than 0");
        }
        change(i -> i.set(JAVA_INT, SsWorlds.BorderInfo.warning_time, Math.max(0, ticks) / 20));
    }

    /** Vanilla's border of a new world. */
    @Override
    public void reset() {
        change(i -> {
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.center_x, 0);
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.center_z, 0);
            fixedSize(i, getMaxSize());
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.damage_per_block, 0.2);
            i.set(JAVA_DOUBLE, SsWorlds.BorderInfo.safe_zone, 5);
            i.set(JAVA_INT, SsWorlds.BorderInfo.warning_blocks, 5);
            i.set(JAVA_INT, SsWorlds.BorderInfo.warning_time, 15);
        });
    }

    /** {@code initialize_border} with this border as the server has it now (a player's own border removed). */
    ClientPackets.Packet initializePacket() {
        MemorySegment info = read();
        return ClientPackets.of("minecraft:initialize_border", new ClientPackets.Buf()
                .f64(info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_x))
                .f64(info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.center_z))
                .f64(info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.diameter))
                .f64(info.get(JAVA_DOUBLE, SsWorlds.BorderInfo.target))
                .varLong(info.get(java.lang.foreign.ValueLayout.JAVA_LONG, SsWorlds.BorderInfo.lerp_ticks))
                .varInt(Layer.server.getMaxWorldSize())
                .varInt(info.get(JAVA_INT, SsWorlds.BorderInfo.warning_blocks))
                .varInt(info.get(JAVA_INT, SsWorlds.BorderInfo.warning_time) * 20));
    }

    @Override
    public double getMaxSize() {
        return 5.9999968E7;
    }

    @Override
    public double getMaxCenterCoordinate() {
        return 2.9999984E7;
    }
}
