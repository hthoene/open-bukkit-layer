// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import com.comphenix.protocol.utility.MinecraftReflection;
import com.google.common.base.Preconditions;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.openbukkit.compat.protocollib.ReflectedFields;

/**
 * Copies the fields of one of Mojang's objects into the public fields of a plugin's class and
 * back, by their order; {@link #field} converts one of them.
 */
public class AutoWrapper<T> implements EquivalentConverter<T> {
    private record Conversion(Function<Object, Object> wrap, Function<Object, Object> unwrap) {}

    private static final Conversion NONE = new Conversion(v -> v, v -> v);

    private final Class<T> wrapperClass;
    private final Class<?> nmsClass;
    private final Field[] wrapperFields;
    private final Field[] nmsFields;
    private final Map<Integer, Conversion> conversions = new HashMap<>();

    private AutoWrapper(Class<T> wrapperClass, Class<?> nmsClass) {
        this.wrapperClass = wrapperClass;
        this.nmsClass = nmsClass;
        this.wrapperFields = Arrays.stream(wrapperClass.getFields())
                .filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .toArray(Field[]::new);
        this.nmsFields = Arrays.stream(nmsClass.getDeclaredFields())
                .filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .toArray(Field[]::new);
    }

    public static <T> AutoWrapper<T> wrap(Class<T> wrapperClass, Class<?> nmsClass) {
        return new AutoWrapper<>(wrapperClass, nmsClass);
    }

    public static <T> AutoWrapper<T> wrap(Class<T> wrapperClass, String nmsClassName) {
        return wrap(wrapperClass, MinecraftReflection.getMinecraftClass(nmsClassName));
    }

    public static <T> AutoWrapper<T> wrap(Class<T> wrapperClass, String nmsClassName, String... aliases) {
        return wrap(wrapperClass, MinecraftReflection.getMinecraftClass(nmsClassName, aliases));
    }

    public AutoWrapper<T> field(int index, Function<Object, Object> wrapper, Function<Object, Object> unwrapper) {
        conversions.put(index, new Conversion(wrapper, unwrapper));
        return this;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public AutoWrapper<T> field(int index, EquivalentConverter converter) {
        return field(index, converter::getSpecific, converter::getGeneric);
    }

    public T wrap(Object nmsObject) {
        Preconditions.checkNotNull(nmsObject);
        T wrapper;
        try {
            wrapper = wrapperClass.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    wrapperClass.getSimpleName() + " has no public constructor without arguments", e);
        }
        for (int i = 0; i < wrapperFields.length; i++) {
            Object value = ReflectedFields.get(nmsFields[i], nmsObject);
            ReflectedFields.set(wrapperFields[i], wrapper, conversion(i).wrap().apply(value));
        }
        return wrapper;
    }

    public Object unwrap(Object wrapper) {
        Preconditions.checkNotNull(wrapper);
        Object nmsObject = ReflectedFields.allocate(nmsClass);
        for (int i = 0; i < wrapperFields.length; i++) {
            Object value = ReflectedFields.get(wrapperFields[i], wrapper);
            ReflectedFields.set(nmsFields[i], nmsObject, conversion(i).unwrap().apply(value));
        }
        return nmsObject;
    }

    private Conversion conversion(int field) {
        return conversions.getOrDefault(field, NONE);
    }

    @Override
    public T getSpecific(Object generic) {
        return wrap(generic);
    }

    @Override
    public Object getGeneric(T specific) {
        return unwrap(specific);
    }

    @Override
    public Class<T> getSpecificType() {
        return wrapperClass;
    }
}
