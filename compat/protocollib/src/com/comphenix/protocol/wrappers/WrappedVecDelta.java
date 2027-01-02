// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import com.google.common.base.Preconditions;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openbukkit.MojangValues;
import org.openbukkit.compat.protocollib.Handles;
import org.openbukkit.compat.protocollib.Wire;

/** How far an entity moved ({@code REL_ENTITY_MOVE}), in 1/4096 blocks: at once or in steps. */
public final class WrappedVecDelta extends AbstractWrapper {
    private final short x;
    private final short y;
    private final short z;
    /** The steps; null for one offset. */
    private final List<Step> steps;

    private final boolean startImmediately;

    private WrappedVecDelta(short x, short y, short z, List<Step> steps, boolean startImmediately) {
        super(WrappedVecDelta.class);
        this.x = x;
        this.y = y;
        this.z = z;
        this.steps = steps;
        this.startImmediately = startImmediately;
        this.handle = this;
    }

    public static WrappedVecDelta fromHandle(Object handle) {
        if (handle instanceof WrappedVecDelta own) {
            return own;
        }
        Wire.In in = new Wire.In(Handles.wire(handle, MojangValues.Kind.VEC_DELTA), 0);
        return read(in, in.varInt());
    }

    public static WrappedVecDelta linear(short deltaX, short deltaY, short deltaZ) {
        return new WrappedVecDelta(deltaX, deltaY, deltaZ, null, false);
    }

    public static WrappedVecDelta stepped(List<Step> steps) {
        Preconditions.checkArgument(steps != null && !steps.isEmpty(), "steps cannot be empty");
        return new WrappedVecDelta((short) 0, (short) 0, (short) 0, List.copyOf(steps), false);
    }

    /** The value in the packets' format, which has the number of steps in another field (0: one offset). */
    public static WrappedVecDelta read(Wire.In in, int count) {
        if (count == 0) {
            return linear(in.i16(), in.i16(), in.i16());
        }
        boolean startImmediately = in.bool();
        List<Step> steps = new ArrayList<>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) {
            int ticks = in.varInt();
            steps.add(new Step(in.i16(), in.i16(), in.i16(), ticks));
        }
        return new WrappedVecDelta((short) 0, (short) 0, (short) 0, List.copyOf(steps), startImmediately);
    }

    /** The number of steps the packets' format has before the value. */
    public int stepCount() {
        return steps == null ? 0 : steps.size();
    }

    public void write(Wire.Out out) {
        if (steps == null) {
            out.i16(x).i16(y).i16(z);
            return;
        }
        out.bool(startImmediately);
        for (Step s : steps) {
            out.varInt(s.ticks).i16(s.x).i16(s.y).i16(s.z);
        }
    }

    /** Mojang's object in NMS mode. */
    @Override
    public Object getHandle() {
        return Handles.mojang(MojangValues.Kind.VEC_DELTA, out -> write(out.varInt(stepCount())), handle);
    }

    @Override
    public Class<?> getHandleType() {
        return Handles.type(MojangValues.Kind.VEC_DELTA, handleType);
    }

    public boolean isStepped() {
        return steps != null;
    }

    private short single(short delta) {
        if (steps != null) {
            throw new IllegalStateException("Stepped deltas have no single offset");
        }
        return delta;
    }

    public short getDeltaX() {
        return single(x);
    }

    public short getDeltaY() {
        return single(y);
    }

    public short getDeltaZ() {
        return single(z);
    }

    public List<Step> getSteps() {
        if (steps == null) {
            throw new IllegalStateException("Linear deltas have no steps");
        }
        return steps;
    }

    public static EquivalentConverter<WrappedVecDelta> getConverter() {
        return Converters.ignoreNull(
                Converters.handle(WrappedVecDelta::getHandle, WrappedVecDelta::fromHandle, WrappedVecDelta.class));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedVecDelta d
                && d.x == x
                && d.y == y
                && d.z == z
                && Objects.equals(d.steps, steps)
                && d.startImmediately == startImmediately;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z, steps, startImmediately);
    }

    @Override
    public String toString() {
        return "WrappedVecDelta["
                + (steps == null ? "deltaX=" + x + ", deltaY=" + y + ", deltaZ=" + z : "steps=" + steps) + "]";
    }

    /** One step: an offset and the ticks it takes. */
    public static final class Step {
        private final short x;
        private final short y;
        private final short z;
        private final int ticks;

        public Step(short deltaX, short deltaY, short deltaZ, int ticks) {
            this.x = deltaX;
            this.y = deltaY;
            this.z = deltaZ;
            this.ticks = ticks;
        }

        public short getDeltaX() {
            return x;
        }

        public short getDeltaY() {
            return y;
        }

        public short getDeltaZ() {
            return z;
        }

        public int getTicks() {
            return ticks;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Step s && s.x == x && s.y == y && s.z == z && s.ticks == ticks;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y, z, ticks);
        }

        @Override
        public String toString() {
            return "Step[deltaX=" + x + ", deltaY=" + y + ", deltaZ=" + z + ", ticks=" + ticks + "]";
        }
    }
}
