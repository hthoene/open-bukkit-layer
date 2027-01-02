// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.reflect;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The fields of one type of a packet, in the order of the Vanilla packet class. On Soulshale a
 * packet is decoded from its wire format into a list of typed fields; a modifier reads and writes
 * the ones of its type and marks the packet changed, so it is encoded again. A modifier of any
 * other class ({@link #forClass}) works on that class's Java fields.
 */
public class StructureModifier<T> {
    /** The fields a modifier works on. */
    public interface Fields {
        Object get(int slot);

        void set(int slot, Object value);

        /** Slots whose type is assignable to {@code type} (null: all). */
        int[] slots(Class<?> type);

        String describe();

        Object target();

        /** The kind of a slot. */
        org.openbukkit.compat.protocollib.Kind kind(int slot);

        /** The Vanilla type of a slot (its class's simple name with type arguments). */
        String type(int slot);

        /** Like {@link #slots(Class)}, only those with these type arguments (packets: all of the type). */
        default int[] slots(Class<?> type, Class<?>[] arguments) {
            return slots(type);
        }

        /** Where the fields of {@code type} are: Mojang's types are in Mojang's packet object. */
        default Fields holding(Class<?> type) {
            return this;
        }

        /** Whether these are an object's Java fields: values go in and out as they are. */
        default boolean plain() {
            return false;
        }

        default java.lang.reflect.Field field(int slot) {
            return org.openbukkit.compat.protocollib.FieldTypes.of(kind(slot));
        }

        default Class<?> targetType() {
            return target().getClass();
        }

        /** The error for an index no field has. */
        default FieldAccessException missing(int index, int[] slots, Class<?> type) {
            return new FieldAccessException("No field with type " + (type == null ? "Object" : type.getName())
                    + " exists at index " + index + " of " + describe()
                    + (slots.length == 0 ? " (the Open Bukkit Layer maps no such field of this packet)" : ""));
        }
    }

    private final Fields fields;
    private final int[] slots;
    private final Class<?> type;
    private final EquivalentConverter<T> converter;

    /** A modifier of the fields of a class; {@link #withTarget} gives it an object. */
    public StructureModifier(Class<?> targetType) {
        this(targetType, null, true);
    }

    public StructureModifier(Class<?> targetType, Class<?> superclassExclude, boolean requireDefault) {
        this(org.openbukkit.compat.protocollib.ReflectedFields.of(targetType, superclassExclude), Object.class);
    }

    private StructureModifier(Fields fields, Class<?> type) {
        this(fields, fields.slots(null), type, null);
    }

    public static StructureModifier<Object> forClass(Class<?> targetType) {
        return new StructureModifier<>(targetType);
    }

    /** A modifier over the slots of {@code fields} that hold {@code type}. */
    public StructureModifier(Fields fields, int[] slots, Class<?> type, EquivalentConverter<T> converter) {
        this.fields = fields;
        this.slots = slots;
        this.type = type;
        this.converter = converter;
    }

    private int slot(int index) {
        if (index < 0 || index >= slots.length) {
            throw fields.missing(index, slots, type);
        }
        return slots[index];
    }

    @SuppressWarnings("unchecked")
    public T read(int index) throws FieldAccessException {
        Object value = fields.get(slot(index));
        if (converter != null) {
            return converter.getSpecific(value);
        }
        if (fields.plain()) {
            return (T) value;
        }
        if (value instanceof org.openbukkit.compat.protocollib.Constant c) {
            return (T) (type == Object.class ? c.wrapped() : c.as(type));
        }
        if (type == Object.class && value instanceof com.comphenix.protocol.wrappers.WrappedChatComponent text) {
            // the generic modifier reads text as Paper's (Adventure) component
            return (T) net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson()
                    .deserialize(text.getJson());
        }
        return (T) (type == Object.class ? org.openbukkit.compat.protocollib.Handles.generic(value) : value);
    }

    /**
     * The Java field at {@code index}; for a packet one with the type of its field (Soulshale's
     * packets have none of their own).
     */
    public java.lang.reflect.Field getField(int index) {
        return fields.field(slot(index));
    }

    public T readSafely(int index) throws FieldAccessException {
        return index >= 0 && index < slots.length ? read(index) : null;
    }

    public Optional<T> optionRead(int index) {
        try {
            return Optional.ofNullable(readSafely(index));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public StructureModifier<T> write(int index, T value) throws FieldAccessException {
        Object generic = converter == null ? value : converter.getGeneric(value);
        if (fields.plain()) {
            fields.set(slot(index), generic);
            return this;
        }
        if (generic instanceof net.kyori.adventure.text.Component text) {
            generic = com.comphenix.protocol.wrappers.WrappedChatComponent.fromHandle(text);
        }
        fields.set(slot(index), org.openbukkit.compat.protocollib.Handles.wrap(generic));
        return this;
    }

    public StructureModifier<T> writeSafely(int index, T value) throws FieldAccessException {
        if (index >= 0 && index < slots.length) {
            write(index, value);
        }
        return this;
    }

    public StructureModifier<T> modify(int index, UnaryOperator<T> select) throws FieldAccessException {
        return write(index, select.apply(read(index)));
    }

    /** Soulshale: fields always hold a value; nothing to fill in. */
    public StructureModifier<T> writeDefaults() throws FieldAccessException {
        return this;
    }

    public Class<?> getFieldType() {
        return type;
    }

    public Class<?> getTargetType() {
        return fields.targetType();
    }

    public Object getTarget() {
        return fields.target();
    }

    public int size() {
        return slots.length;
    }

    public List<T> getValues() throws FieldAccessException {
        List<T> out = new ArrayList<>(slots.length);
        for (int i = 0; i < slots.length; i++) {
            out.add(read(i));
        }
        return out;
    }

    public <R> StructureModifier<R> withType(Class<?> fieldType) {
        return withType(fieldType, null);
    }

    public <R> StructureModifier<R> withType(Class<?> fieldType, EquivalentConverter<R> converter) {
        return withParamType(fieldType, converter);
    }

    public <R> StructureModifier<R> withParamType(
            Class<?> fieldType, EquivalentConverter<R> converter, Class<?>... paramTypes) {
        Fields in = fields.holding(fieldType);
        int[] matching = fieldType == null ? new int[0] : in.slots(fieldType, paramTypes);
        return new StructureModifier<>(in, matching, fieldType, converter);
    }

    public StructureModifier<T> withTarget(Object target) {
        if (target instanceof com.comphenix.protocol.events.PacketContainer p) {
            return p.getModifier().withType(type, converter);
        }
        if (target != null && target == getTarget()) {
            return this;
        }
        if (fields instanceof org.openbukkit.compat.protocollib.ReflectedFields own) {
            return new StructureModifier<>(own.on(target), slots, type, converter);
        }
        throw new FieldAccessException(
                "Open Bukkit Layer: " + describe(target) + " is no target for the fields of " + fields.describe());
    }

    private static String describe(Object target) {
        return target == null ? "null" : target.getClass().getName();
    }

    @Override
    public String toString() {
        return "StructureModifier[fieldType=" + (type == null ? "Object" : type.getName()) + ", size=" + slots.length
                + "]";
    }
}
