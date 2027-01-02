// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import java.util.Objects;
import org.bukkit.util.Vector;
import org.openbukkit.MojangValues;
import org.openbukkit.compat.protocollib.Handles;
import org.openbukkit.compat.protocollib.Wire;

/** Where an entity is, how it moves and where it looks ({@code POSITION}, {@code ENTITY_TELEPORT}). */
public class WrappedPositionMoveRotation extends AbstractWrapper {
    private Vector position;
    private Vector deltaMovement;
    private float yRot;
    private float xRot;

    private WrappedPositionMoveRotation(Vector position, Vector deltaMovement, float yRot, float xRot) {
        super(WrappedPositionMoveRotation.class);
        this.position = copy(position);
        this.deltaMovement = copy(deltaMovement);
        this.yRot = yRot;
        this.xRot = xRot;
        this.handle = this;
    }

    private static Vector copy(Vector v) {
        return v == null ? null : v.clone();
    }

    public static WrappedPositionMoveRotation fromHandle(Object handle) {
        if (handle instanceof WrappedPositionMoveRotation own) {
            return create(own.position, own.deltaMovement, own.yRot, own.xRot);
        }
        return read(new Wire.In(Handles.wire(handle, MojangValues.Kind.POSITION_MOVE_ROTATION), 0));
    }

    public static WrappedPositionMoveRotation create(Vector position, Vector deltaMovement, float yRot, float xRot) {
        return new WrappedPositionMoveRotation(position, deltaMovement, yRot, xRot);
    }

    /** The value in the packets' format. */
    public static WrappedPositionMoveRotation read(Wire.In in) {
        return create(
                new Vector(in.f64(), in.f64(), in.f64()), new Vector(in.f64(), in.f64(), in.f64()), in.f32(), in.f32());
    }

    public void write(Wire.Out out) {
        out.f64(position.getX()).f64(position.getY()).f64(position.getZ());
        out.f64(deltaMovement.getX()).f64(deltaMovement.getY()).f64(deltaMovement.getZ());
        out.f32(yRot).f32(xRot);
    }

    /** Mojang's object in NMS mode, as this one is now. */
    @Override
    public Object getHandle() {
        return Handles.mojang(MojangValues.Kind.POSITION_MOVE_ROTATION, this::write, handle);
    }

    @Override
    public Class<?> getHandleType() {
        return Handles.type(MojangValues.Kind.POSITION_MOVE_ROTATION, handleType);
    }

    public Vector getPosition() {
        return copy(position);
    }

    public void setPosition(Vector position) {
        this.position = copy(position);
    }

    public Vector getDeltaMovement() {
        return copy(deltaMovement);
    }

    public void setDeltaMovement(Vector deltaMovement) {
        this.deltaMovement = copy(deltaMovement);
    }

    public float getYRot() {
        return yRot;
    }

    public void setYRot(float yRot) {
        this.yRot = yRot;
    }

    public float getXRot() {
        return xRot;
    }

    public void setXRot(float xRot) {
        this.xRot = xRot;
    }

    public static EquivalentConverter<WrappedPositionMoveRotation> getConverter() {
        return Converters.ignoreNull(Converters.handle(
                WrappedPositionMoveRotation::getHandle,
                WrappedPositionMoveRotation::fromHandle,
                WrappedPositionMoveRotation.class));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedPositionMoveRotation p
                && Objects.equals(p.position, position)
                && Objects.equals(p.deltaMovement, deltaMovement)
                && Float.compare(p.yRot, yRot) == 0
                && Float.compare(p.xRot, xRot) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(position, deltaMovement, yRot, xRot);
    }

    @Override
    public String toString() {
        return "WrappedPositionMoveRotation[position=" + position + ", deltaMovement=" + deltaMovement + ", yRot="
                + yRot + ", xRot=" + xRot + "]";
    }
}
