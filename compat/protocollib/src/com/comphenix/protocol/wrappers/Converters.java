// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.openbukkit.MojangValues;

/** Converters made of functions and of other converters. */
public class Converters {
    public Converters() {}

    /** A converter of these functions. */
    public static <T> EquivalentConverter<T> handle(
            Function<T, Object> toHandle, Function<Object, T> fromHandle, Class<T> specificType) {
        return new EquivalentConverter<>() {
            @Override
            public Object getGeneric(T specific) {
                return toHandle.apply(specific);
            }

            @Override
            public T getSpecific(Object generic) {
                return fromHandle.apply(generic);
            }

            @Override
            public Class<T> getSpecificType() {
                return specificType;
            }
        };
    }

    /** {@code converter} with null for null both ways. */
    public static <T> EquivalentConverter<T> ignoreNull(EquivalentConverter<T> converter) {
        return handle(
                specific -> specific == null ? null : converter.getGeneric(specific),
                generic -> generic == null ? null : converter.getSpecific(generic),
                converter.getSpecificType());
    }

    /** Values as they are. */
    @SuppressWarnings("unchecked")
    public static <T> EquivalentConverter<T> passthrough(Class<T> specificType) {
        return handle(specific -> specific, generic -> (T) generic, specificType);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> EquivalentConverter<Optional<T>> optional(EquivalentConverter<T> converter) {
        return handle(
                specific -> ((Optional<T>) specific).map(converter::getGeneric),
                generic -> generic == null ? Optional.empty() : ((Optional<?>) generic).map(converter::getSpecific),
                (Class) Optional.class);
    }

    /** Mojang's holders of registry entries {@code converter} converts (NMS mode). */
    public static <T> EquivalentConverter<T> holder(EquivalentConverter<T> converter) {
        return ignoreNull(handle(
                specific -> MojangValues.holder(converter.getGeneric(specific)),
                holder -> converter.getSpecific(MojangValues.held(holder)),
                converter.getSpecificType()));
    }

    /**
     * Collections of converted values, without those a null comes out for. {@code toSpecific} and
     * {@code toGeneric} make the collection of the values.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T, C extends Collection<T>> EquivalentConverter<C> collection(
            EquivalentConverter<T> converter,
            Class<?> type,
            Function<List<T>, C> toSpecific,
            Function<List<Object>, Collection<?>> toGeneric) {
        return handle(
                specific -> specific == null ? null : toGeneric.apply(converted(specific, converter::getGeneric)),
                generic -> generic instanceof Collection<?> c
                        ? toSpecific.apply(converted(c, converter::getSpecific))
                        : null,
                (Class) type);
    }

    private static <A, B> List<B> converted(Collection<A> values, Function<? super A, B> conversion) {
        List<B> out = new ArrayList<>(values.size());
        for (A value : values) {
            B converted = value == null ? null : conversion.apply(value);
            if (converted != null) {
                out.add(converted);
            }
        }
        return out;
    }

    /** A list as it is, anything else as a new list. */
    public static <T> List<T> toList(Iterable<? extends T> iterable) {
        if (iterable instanceof List<?>) {
            @SuppressWarnings("unchecked")
            List<T> list = (List<T>) iterable;
            return list;
        }
        List<T> out = new ArrayList<>();
        iterable.forEach(out::add);
        return out;
    }
}
