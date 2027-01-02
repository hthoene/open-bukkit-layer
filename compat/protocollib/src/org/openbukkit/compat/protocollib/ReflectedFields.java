// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.protocollib;

import com.comphenix.protocol.reflect.FieldAccessException;
import com.comphenix.protocol.reflect.StructureModifier;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * The Java fields of any object for {@code StructureModifier}: those of its class first, then
 * those of its superclasses, without static ones. Mojang's packet objects are read this way where
 * a plugin asks for fields by Mojang's types (NMS mode).
 */
public final class ReflectedFields implements StructureModifier.Fields {
    private static final ClassValue<Field[]> FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers())) {
                        out.add(f);
                    }
                }
            }
            return out.toArray(Field[]::new);
        }
    };

    /** Sets the fields {@code Field.set} refuses (those of records); looked up with the first one. */
    private static final class Trusted {
        static final MethodHandles.Lookup LOOKUP;
        static final MethodHandle ALLOCATE;

        static {
            try {
                Class<?> type = Class.forName("sun.misc.Unsafe");
                Field unsafe = type.getDeclaredField("theUnsafe");
                unsafe.setAccessible(true);
                Object u = unsafe.get(null);
                Field lookup = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
                Object base = type.getMethod("staticFieldBase", Field.class).invoke(u, lookup);
                Object offset = type.getMethod("staticFieldOffset", Field.class).invoke(u, lookup);
                LOOKUP = (MethodHandles.Lookup)
                        type.getMethod("getObject", Object.class, long.class).invoke(u, base, offset);
                ALLOCATE = MethodHandles.lookup()
                        .unreflect(type.getMethod("allocateInstance", Class.class))
                        .bindTo(u);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private final Class<?> type;
    private final Field[] fields;
    /** The object, asked for at each access; null without one. */
    private final Supplier<Object> target;

    private ReflectedFields(Class<?> type, Field[] fields, Supplier<Object> target) {
        this.type = type;
        this.fields = fields;
        this.target = target;
    }

    /** The fields of {@code type}, without an object to read them from yet. */
    public static ReflectedFields of(Class<?> type, Class<?> superclassExclude) {
        Field[] all = FIELDS.get(type);
        if (superclassExclude != null) {
            all = Arrays.stream(all)
                    .filter(f -> !f.getDeclaringClass().isAssignableFrom(superclassExclude))
                    .toArray(Field[]::new);
        }
        return new ReflectedFields(type, all, null);
    }

    /** The fields of the object {@code target} gives, which is always one of {@code type}. */
    public static ReflectedFields of(Class<?> type, Supplier<Object> target) {
        return new ReflectedFields(type, FIELDS.get(type), target);
    }

    /** The same fields of {@code object}. */
    public ReflectedFields on(Object object) {
        return new ReflectedFields(type, fields, object == null ? null : () -> object);
    }

    private Object object() {
        if (target == null) {
            throw new IllegalStateException("Cannot read from modifier which has no target!");
        }
        return target.get();
    }

    /** A new object of {@code type} whose constructors did not run. */
    public static Object allocate(Class<?> type) {
        try {
            return Trusted.ALLOCATE.invoke(type);
        } catch (Throwable e) {
            throw new IllegalStateException("Unable to create a " + type.getName(), e);
        }
    }

    @Override
    public Object get(int slot) {
        return get(fields[slot], object());
    }

    /** Reads any field of an object. */
    public static Object get(Field field, Object from) {
        try {
            field.setAccessible(true);
            return field.get(from);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Unable to read field value of " + field, e);
        }
    }

    @Override
    public void set(int slot, Object value) {
        set(fields[slot], object(), value);
    }

    /** Writes any field of an object, those of a record too. */
    public static void set(Field field, Object in, Object value) {
        try {
            field.setAccessible(true);
            if (!in.getClass().isRecord()) {
                field.set(in, value);
                return;
            }
            MethodHandle setter =
                    Trusted.LOOKUP.findSetter(field.getDeclaringClass(), field.getName(), field.getType());
            setter.invoke(in, value);
        } catch (Throwable e) {
            throw new IllegalStateException("Unable to set value of field " + field, e);
        }
    }

    @Override
    public int[] slots(Class<?> wanted) {
        return slots(wanted, new Class<?>[0]);
    }

    @Override
    public int[] slots(Class<?> wanted, Class<?>[] arguments) {
        int[] out = new int[fields.length];
        int n = 0;
        for (int i = 0; i < fields.length; i++) {
            if ((wanted == null || wanted.isAssignableFrom(fields[i].getType()))
                    && (arguments.length == 0 || Arrays.equals(arguments, arguments(fields[i])))) {
                out[n++] = i;
            }
        }
        return Arrays.copyOf(out, n);
    }

    /** The classes of a field's type arguments; null for an argument that is none. */
    private static Class<?>[] arguments(Field field) {
        if (!(field.getGenericType() instanceof ParameterizedType p)) {
            return new Class<?>[0];
        }
        return Arrays.stream(p.getActualTypeArguments())
                .map(ReflectedFields::raw)
                .toArray(Class<?>[]::new);
    }

    private static Class<?> raw(Type type) {
        return type instanceof Class<?> c ? c : type instanceof ParameterizedType p ? raw(p.getRawType()) : null;
    }

    @Override
    public FieldAccessException missing(int index, int[] slots, Class<?> wanted) {
        return new FieldAccessException("Field index " + index + " is out of bounds for length " + slots.length);
    }

    @Override
    public boolean plain() {
        return true;
    }

    @Override
    public String describe() {
        return type.getName();
    }

    @Override
    public Object target() {
        return target == null ? null : target.get();
    }

    @Override
    public Class<?> targetType() {
        return type;
    }

    @Override
    public Kind kind(int slot) {
        return Kind.RAW;
    }

    @Override
    public Field field(int slot) {
        return fields[slot];
    }

    @Override
    public String type(int slot) {
        return fields[slot].getType().getSimpleName();
    }
}
