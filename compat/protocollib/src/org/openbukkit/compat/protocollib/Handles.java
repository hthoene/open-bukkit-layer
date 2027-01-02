// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.protocollib;

import com.comphenix.protocol.wrappers.AbstractWrapper;
import com.comphenix.protocol.wrappers.WrappedBlockData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import com.comphenix.protocol.wrappers.WrappedDataWatcher;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.comphenix.protocol.wrappers.WrappedPositionMoveRotation;
import com.comphenix.protocol.wrappers.WrappedPositionPath;
import com.comphenix.protocol.wrappers.WrappedSignedProperty;
import com.comphenix.protocol.wrappers.WrappedVecDelta;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.bukkit.damage.DamageType;
import org.bukkit.util.Vector;
import org.openbukkit.MojangValues;

/**
 * Mojang's objects in NMS mode, as ProtocolLib's wrappers have them for handles. Packets hold the
 * wrappers: what a plugin gives as Mojang's object is wrapped on its way in.
 */
public final class Handles {
    private Handles() {}

    /** {@code value} with Mojang's objects in it (also in an optional or a list) wrapped. */
    public static Object wrap(Object value) {
        if (value == null
                || value instanceof AbstractWrapper
                || value instanceof Number
                || value instanceof String
                || value instanceof Boolean
                || !MojangValues.ready()) {
            return value;
        }
        if (value instanceof Optional<?> o) {
            return o.map(Handles::wrap);
        }
        if (value instanceof List<?> list) {
            List<Object> wrapped = null;
            for (int i = 0; i < list.size(); i++) {
                Object old = list.get(i);
                Object now = wrap(old);
                if (now != old && !now.equals(old)) {
                    wrapped = wrapped == null ? new ArrayList<>(list) : wrapped;
                    wrapped.set(i, now);
                }
            }
            return wrapped == null ? value : wrapped;
        }
        return switch (MojangValues.kind(value)) {
            case COMPONENT -> WrappedChatComponent.fromHandle(value);
            case BLOCK_STATE -> WrappedBlockData.fromHandle(value);
            case PROFILE -> WrappedGameProfile.fromHandle(value);
            case PROPERTY -> WrappedSignedProperty.fromHandle(value);
            case SERIALIZER -> WrappedDataWatcher.Registry.fromHandle(value);
            case DATA_VALUE -> new WrappedDataValue(value);
            case ACCESSOR -> new WrappedDataWatcher.WrappedDataWatcherObject(value);
            case VEC3 -> vector(value);
            case DAMAGE_TYPE -> damageType(value);
            case POSITION_MOVE_ROTATION -> WrappedPositionMoveRotation.fromHandle(value);
            case POSITION_PATH -> WrappedPositionPath.fromHandle(value);
            case VEC_DELTA -> WrappedVecDelta.fromHandle(value);
            case null -> value;
        };
    }

    /** A Mojang {@code Vec3} as Bukkit's vector. */
    public static Vector vector(Object vec3) {
        Wire.In in = new Wire.In(MojangValues.encode(vec3), 0);
        return new Vector(in.f64(), in.f64(), in.f64());
    }

    /** Bukkit's vector as Mojang's {@code Vec3}, outside NMS mode as it is. */
    public static Object vec3(Vector v) {
        byte[] wire = new Wire.Out().f64(v.getX()).f64(v.getY()).f64(v.getZ()).bytes();
        return or(MojangValues.decode(MojangValues.Kind.VEC3, wire), v);
    }

    /** A Mojang holder of a damage type as Bukkit's; the holder itself for a type Bukkit does not know. */
    public static Object damageType(Object holder) {
        DamageType type = Registries.damageType(new Wire.In(MojangValues.encode(holder), 0).varInt());
        return type != null ? type : holder;
    }

    /** The wire bytes of a Mojang value of {@code kind}; fails for anything else. */
    public static byte[] wire(Object handle, MojangValues.Kind kind) {
        if (handle == null) {
            throw new IllegalArgumentException("handle cannot be NULL.");
        }
        if (!is(handle, kind)) {
            throw new IllegalArgumentException(
                    "handle (" + handle + ") is no " + type(kind, Object.class).getName());
        }
        return MojangValues.encode(handle);
    }

    /** Mojang's value of {@code kind} that {@code writer} writes; {@code own} outside NMS mode. */
    public static Object mojang(MojangValues.Kind kind, Consumer<Wire.Out> writer, Object own) {
        if (!MojangValues.ready()) {
            return own;
        }
        Wire.Out out = new Wire.Out();
        writer.accept(out);
        return or(MojangValues.decode(kind, out.bytes()), own);
    }

    /** What the generic modifier reads for a field value: Mojang's object for the types without a Bukkit one. */
    public static Object generic(Object value) {
        return value instanceof WrappedPositionMoveRotation
                        || value instanceof WrappedPositionPath
                        || value instanceof WrappedVecDelta
                ? ((AbstractWrapper) value).getHandle()
                : value;
    }

    /** {@code value} with its wrappers (also in an optional) as their handles. */
    public static Object unwrap(Object value) {
        if (value instanceof Optional<?> o) {
            return o.map(Handles::unwrap);
        }
        return value instanceof AbstractWrapper w ? w.getHandle() : value;
    }

    /** Whether {@code value} is Mojang's object of a kind. */
    public static boolean is(Object value, MojangValues.Kind kind) {
        return MojangValues.kind(value) == kind;
    }

    /** Mojang's object, where there is one, else the wrapper's own handle. */
    public static Object or(Object mojang, Object own) {
        return mojang != null ? mojang : own;
    }

    /** Mojang's class of a kind, outside NMS mode {@code own}. */
    public static Class<?> type(MojangValues.Kind kind, Class<?> own) {
        Class<?> type = MojangValues.type(kind);
        return type != null ? type : own;
    }

    /** Mojang's data value; null when it has none. */
    public static Object dataValue(WrappedDataValue value) {
        return MojangValues.ready() && !(value.getValue() instanceof Entries.RawValues)
                ? MojangValues.dataValue(Entries.encode(value))
                : null;
    }

    /** What a Mojang data value holds. */
    public static WrappedDataValue readDataValue(Object value) {
        return Entries.decode(MojangValues.dataValueBytes(value));
    }
}
