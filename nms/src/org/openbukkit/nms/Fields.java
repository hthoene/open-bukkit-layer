// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Creates shadow objects without running Mojang's constructors (a shadow server has no world
 * storage, chunk map or tick thread to construct) and fills the fields plugins and Mojang's own
 * code read.
 */
final class Fields {
    private Fields() {}

    /** {@code sun.misc.Unsafe.allocateInstance}, looked up by name (jdk.unsupported). */
    private static final java.lang.invoke.MethodHandle ALLOCATE;

    private static final Map<String, Field> CACHE = new ConcurrentHashMap<>();

    static {
        try {
            Class<?> type = Class.forName("sun.misc.Unsafe");
            Field f = type.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            ALLOCATE = java.lang.invoke.MethodHandles.lookup()
                    .findVirtual(
                            type, "allocateInstance", java.lang.invoke.MethodType.methodType(Object.class, Class.class))
                    .bindTo(f.get(null));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** A new instance of {@code type} whose constructors did not run (every field zero/null). */
    static <T> T allocate(Class<T> type) {
        try {
            return type.cast((Object) ALLOCATE.invokeExact(type));
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field field(Class<?> owner, String name) {
        return CACHE.computeIfAbsent(owner.getName() + '.' + name, k -> {
            try {
                Field f = owner.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException("Mojang's " + owner.getName() + " has no field " + name, e);
            }
        });
    }

    /** Sets a field declared by {@code owner} (final instance fields too). */
    static void set(Object target, Class<?> owner, String name, Object value) {
        try {
            field(owner, name).set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static void setInt(Object target, Class<?> owner, String name, int value) {
        try {
            field(owner, name).setInt(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static Object get(Object target, Class<?> owner, String name) {
        try {
            return field(owner, name).get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
