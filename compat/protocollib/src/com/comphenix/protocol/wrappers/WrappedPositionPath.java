// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import com.google.common.base.Preconditions;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.bukkit.util.Vector;
import org.openbukkit.MojangValues;
import org.openbukkit.compat.protocollib.Handles;
import org.openbukkit.compat.protocollib.Wire;

/** The way an entity takes to its new position ({@code ENTITY_POSITION_SYNC}): straight or in steps. */
public final class WrappedPositionPath extends AbstractWrapper {
    /** The end of a straight path; null for one in steps. */
    private final Vector end;
    /** The steps; null for a straight path. */
    private final List<Step> steps;

    private final boolean startImmediately;

    private WrappedPositionPath(Vector end, List<Step> steps, boolean startImmediately) {
        super(WrappedPositionPath.class);
        this.end = end;
        this.steps = steps;
        this.startImmediately = startImmediately;
        this.handle = this;
    }

    public static WrappedPositionPath fromHandle(Object handle) {
        return handle instanceof WrappedPositionPath own
                ? own
                : read(new Wire.In(Handles.wire(handle, MojangValues.Kind.POSITION_PATH), 0));
    }

    public static WrappedPositionPath linear(Vector position) {
        Preconditions.checkNotNull(position, "position cannot be NULL");
        return new WrappedPositionPath(position.clone(), null, false);
    }

    public static WrappedPositionPath stepped(List<Step> steps) {
        Preconditions.checkArgument(steps != null && !steps.isEmpty(), "steps cannot be empty");
        return new WrappedPositionPath(null, List.copyOf(steps), false);
    }

    /** The value in the packets' format. */
    public static WrappedPositionPath read(Wire.In in) {
        if (in.varInt() == 0) {
            return linear(vector(in));
        }
        int n = in.varInt();
        List<Step> steps = new ArrayList<>(Math.min(n, 1024));
        for (int i = 0; i < n; i++) {
            steps.add(new Step(vector(in), in.varInt()));
        }
        return new WrappedPositionPath(null, List.copyOf(steps), in.bool());
    }

    private static Vector vector(Wire.In in) {
        return new Vector(in.f64(), in.f64(), in.f64());
    }

    public void write(Wire.Out out) {
        if (steps == null) {
            write(out.varInt(0), end);
            return;
        }
        out.varInt(1).varInt(steps.size());
        for (Step step : steps) {
            write(out, step.position);
            out.varInt(step.tickOffset);
        }
        out.bool(startImmediately);
    }

    private static void write(Wire.Out out, Vector v) {
        out.f64(v.getX()).f64(v.getY()).f64(v.getZ());
    }

    /** Mojang's object in NMS mode. */
    @Override
    public Object getHandle() {
        return Handles.mojang(MojangValues.Kind.POSITION_PATH, this::write, handle);
    }

    @Override
    public Class<?> getHandleType() {
        return Handles.type(MojangValues.Kind.POSITION_PATH, handleType);
    }

    public boolean isStepped() {
        return steps != null;
    }

    public Vector getEndPosition() {
        return steps == null ? end.clone() : steps.getLast().getPosition();
    }

    public List<Step> getSteps() {
        if (steps == null) {
            throw new IllegalStateException("Linear paths have no steps");
        }
        return steps;
    }

    public static EquivalentConverter<WrappedPositionPath> getConverter() {
        return Converters.ignoreNull(Converters.handle(
                WrappedPositionPath::getHandle, WrappedPositionPath::fromHandle, WrappedPositionPath.class));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedPositionPath p
                && Objects.equals(p.end, end)
                && Objects.equals(p.steps, steps)
                && p.startImmediately == startImmediately;
    }

    @Override
    public int hashCode() {
        return Objects.hash(end, steps, startImmediately);
    }

    @Override
    public String toString() {
        return "WrappedPositionPath[" + (steps == null ? "position=" + end : "steps=" + steps) + "]";
    }

    /** One step: a position and the ticks until it is reached. */
    public static final class Step {
        private final Vector position;
        private final int tickOffset;

        public Step(Vector position, int tickOffset) {
            this.position = position.clone();
            this.tickOffset = tickOffset;
        }

        public Vector getPosition() {
            return position.clone();
        }

        public int getTickOffset() {
            return tickOffset;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Step s && s.position.equals(position) && s.tickOffset == tickOffset;
        }

        @Override
        public int hashCode() {
            return Objects.hash(position, tickOffset);
        }

        @Override
        public String toString() {
            return "Step[position=" + position + ", tickOffset=" + tickOffset + "]";
        }
    }
}
