// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.util.OldEnum;

/**
 * The enum behaviour of API types that were enums in older Bukkit versions and are interfaces now
 * ({@code Biome}, {@code Sound}, {@code Attribute}, {@code Villager.Profession}, ... : the
 * sub-interfaces of {@link OldEnum}). Classes of plugins built against such an older API are
 * rewritten to call these methods instead of the enum methods they were compiled to
 * ({@link LegacyApi}). A former enum's constants are its registry's entries in registry order,
 * then its constants outside the registry (e.g. {@code Biome.CUSTOM}); the ordinal is the index
 * in that order, so {@code values()[x.ordinal()] == x} as for an enum.
 *
 * <p>Every method also accepts real enums and then behaves as {@link Enum} does.
 */
public final class LegacyEnums {
    private LegacyEnums() {}

    private record Table(
            Class<?> type, Object[] values, IdentityHashMap<Object, Integer> ordinals, Map<String, Object> byName) {}

    private static final ClassValue<Table> TABLES = new ClassValue<>() {
        @Override
        protected Table computeValue(Class<?> type) {
            return table(type);
        }
    };

    /** Internal name → whether it is a former enum of the API. */
    private static final Map<String, Boolean> FORMER = new ConcurrentHashMap<>();

    /** Whether the API class of this internal name was an enum and is an {@link OldEnum} interface now. */
    static boolean isFormer(String internalName, ClassLoader api) {
        if (!internalName.startsWith("org/bukkit/") && !internalName.startsWith("io/papermc/")) {
            return false;
        }
        return FORMER.computeIfAbsent(internalName, n -> {
            try {
                return isFormer(Class.forName(n.replace('/', '.'), false, api));
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        });
    }

    static boolean isFormer(Class<?> c) {
        return c.isInterface() && c != OldEnum.class && OldEnum.class.isAssignableFrom(c);
    }

    private static Table table(Class<?> type) {
        List<Object> values = new ArrayList<>();
        IdentityHashMap<Object, Integer> ordinals = new IdentityHashMap<>();
        Map<String, Object> byName = new HashMap<>();
        try {
            for (Object v : (Object[]) type.getMethod("values").invoke(null)) {
                if (v != null && ordinals.putIfAbsent(v, values.size()) == null) {
                    values.add(v);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Open Bukkit Layer: " + type.getName() + ".values() failed", e);
        }
        for (Field f : type.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == type) {
                try {
                    Object v = f.get(null);
                    if (v != null) {
                        if (ordinals.putIfAbsent(v, values.size()) == null) {
                            values.add(v);
                        }
                        byName.put(f.getName(), v);
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // a constant that cannot be read is not a value
                }
            }
        }
        for (Object v : values) {
            byName.putIfAbsent(((OldEnum<?>) v).name(), v);
        }
        Object[] array = (Object[]) Array.newInstance(type, values.size());
        return new Table(type, values.toArray(array), ordinals, Map.copyOf(byName));
    }

    private static Table tableOf(Object value) {
        return TABLES.get(getDeclaringClass(value));
    }

    /** {@code Enum.name()}. */
    public static String name(Object value) {
        return value instanceof Enum<?> e ? e.name() : ((OldEnum<?>) value).name();
    }

    /** {@code Enum.ordinal()}. */
    public static int ordinal(Object value) {
        if (value instanceof Enum<?> e) {
            return e.ordinal();
        }
        Table t = tableOf(value);
        Integer i = t.ordinals.get(value);
        if (i == null) {
            Object same = t.byName.get(name(value));
            i = same != null ? t.ordinals.get(same) : null;
        }
        if (i == null) {
            throw new IllegalArgumentException(
                    "Open Bukkit Layer: " + value + " is not a value of " + t.type.getName());
        }
        return i;
    }

    /** {@code Enum.compareTo(Enum)}. */
    public static int compareTo(Object value, Object other) {
        if (getDeclaringClass(value) != getDeclaringClass(other)) {
            throw new ClassCastException();
        }
        return ordinal(value) - ordinal(other);
    }

    /** {@code Enum.getDeclaringClass()}: for a former enum the API interface the value implements. */
    public static Class<?> getDeclaringClass(Object value) {
        if (value instanceof Enum<?> e) {
            return e.getDeclaringClass();
        }
        Class<?> found = declaringInterface(value.getClass());
        if (found == null) {
            throw new ClassCastException(value.getClass().getName() + " is not an enum");
        }
        return found;
    }

    private static Class<?> declaringInterface(Class<?> c) {
        for (; c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                Class<?> f = isFormer(i) ? i : declaringInterface(i);
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    /** {@code values()} of an enum or former enum: a new array typed as {@code type[]}. */
    public static Object[] values(Class<?> type) {
        return universe(type).clone();
    }

    /** The values without a copy (not to be changed). */
    static Object[] universe(Class<?> type) {
        if (type.isEnum()) {
            return type.getEnumConstants();
        }
        if (!isFormer(type)) {
            throw new ClassCastException(type + " not an enum");
        }
        return TABLES.get(type).values;
    }

    /**
     * {@code valueOf(String)} / {@code Enum.valueOf(Class, String)}: for a former enum the constant
     * of that name, else of its new name when the API renamed it ({@link LegacyNames}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object valueOf(Class<?> type, String name) {
        if (name == null) {
            throw new NullPointerException("Name is null");
        }
        if (type.isEnum()) {
            return Enum.valueOf((Class) type, name);
        }
        if (!isFormer(type)) {
            throw new IllegalArgumentException(type.getName() + " is not an enum class");
        }
        Table t = TABLES.get(type);
        Object v = t.byName.get(name);
        if (v == null) {
            String to = LegacyNames.newName(type.getName().replace('.', '/'), name);
            v = to != null ? t.byName.get(to) : null;
        }
        if (v == null) {
            throw new IllegalArgumentException("No enum constant " + type.getCanonicalName() + "." + name);
        }
        return v;
    }

    /** {@code Class.getEnumConstants()}, with the values of a former enum. */
    public static Object[] getEnumConstants(Class<?> type) {
        return isFormer(type) ? values(type) : type.getEnumConstants();
    }
}
