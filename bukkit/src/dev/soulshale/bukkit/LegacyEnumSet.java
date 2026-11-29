// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.AbstractSet;
import java.util.BitSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Stands in for {@link java.util.EnumSet} in plugins built against an older API that make enum
 * sets of former enums ({@link LegacyEnums}): {@code EnumSet} only takes real enums. The same
 * static methods as {@code EnumSet} (with {@code Object} for {@code Enum} in their signatures, so
 * an interface value verifies), a bit per ordinal, iteration in ordinal order. Real enums work too.
 */
public final class LegacyEnumSet<E> extends AbstractSet<E> implements Cloneable {
    private final Class<?> type;
    private final Object[] universe;
    private BitSet bits;

    private LegacyEnumSet(Class<?> type, Object[] universe, BitSet bits) {
        this.type = type;
        this.universe = universe;
        this.bits = bits;
    }

    public static <E> LegacyEnumSet<E> noneOf(Class<E> type) {
        return new LegacyEnumSet<>(type, LegacyEnums.universe(type), new BitSet());
    }

    public static <E> LegacyEnumSet<E> allOf(Class<E> type) {
        LegacyEnumSet<E> s = noneOf(type);
        s.bits.set(0, s.universe.length);
        return s;
    }

    public static <E> LegacyEnumSet<E> copyOf(LegacyEnumSet<E> s) {
        return s.clone();
    }

    @SuppressWarnings("unchecked")
    public static <E> LegacyEnumSet<E> copyOf(Collection<E> c) {
        if (c instanceof LegacyEnumSet<E> s) {
            return s.clone();
        }
        Iterator<E> i = c.iterator();
        if (!i.hasNext()) {
            throw new IllegalArgumentException("Collection is empty");
        }
        E first = i.next();
        LegacyEnumSet<E> s = noneOf((Class<E>) LegacyEnums.getDeclaringClass(first));
        s.add(first);
        while (i.hasNext()) {
            s.add(i.next());
        }
        return s;
    }

    public static <E> LegacyEnumSet<E> complementOf(LegacyEnumSet<E> s) {
        LegacyEnumSet<E> out = s.clone();
        out.bits.flip(0, out.universe.length);
        return out;
    }

    @SafeVarargs
    public static <E> LegacyEnumSet<E> of(E first, E... rest) {
        LegacyEnumSet<E> s = of(first);
        for (E e : rest) {
            s.add(e);
        }
        return s;
    }

    @SuppressWarnings("unchecked")
    public static <E> LegacyEnumSet<E> of(E e) {
        LegacyEnumSet<E> s = noneOf((Class<E>) LegacyEnums.getDeclaringClass(e));
        s.add(e);
        return s;
    }

    public static <E> LegacyEnumSet<E> of(E e1, E e2) {
        LegacyEnumSet<E> s = of(e1);
        s.add(e2);
        return s;
    }

    public static <E> LegacyEnumSet<E> of(E e1, E e2, E e3) {
        LegacyEnumSet<E> s = of(e1, e2);
        s.add(e3);
        return s;
    }

    public static <E> LegacyEnumSet<E> of(E e1, E e2, E e3, E e4) {
        LegacyEnumSet<E> s = of(e1, e2, e3);
        s.add(e4);
        return s;
    }

    public static <E> LegacyEnumSet<E> of(E e1, E e2, E e3, E e4, E e5) {
        LegacyEnumSet<E> s = of(e1, e2, e3, e4);
        s.add(e5);
        return s;
    }

    public static <E> LegacyEnumSet<E> range(E from, E to) {
        LegacyEnumSet<E> s = of(from);
        int a = LegacyEnums.ordinal(from);
        int b = LegacyEnums.ordinal(s.check(to));
        if (a > b) {
            throw new IllegalArgumentException(from + " > " + to);
        }
        s.bits.set(a, b + 1);
        return s;
    }

    private Object check(Object e) {
        if (e == null) {
            throw new NullPointerException();
        }
        if (!type.isInstance(e)) {
            throw new ClassCastException(e.getClass() + " != " + type);
        }
        return e;
    }

    @Override
    public boolean add(E e) {
        int i = LegacyEnums.ordinal(check(e));
        boolean had = bits.get(i);
        bits.set(i);
        return !had;
    }

    @Override
    public boolean remove(Object o) {
        if (o == null || !type.isInstance(o)) {
            return false;
        }
        int i = LegacyEnums.ordinal(o);
        boolean had = bits.get(i);
        bits.clear(i);
        return had;
    }

    @Override
    public boolean contains(Object o) {
        return o != null && type.isInstance(o) && bits.get(LegacyEnums.ordinal(o));
    }

    @Override
    public int size() {
        return bits.cardinality();
    }

    @Override
    public boolean isEmpty() {
        return bits.isEmpty();
    }

    @Override
    public void clear() {
        bits.clear();
    }

    @Override
    public Iterator<E> iterator() {
        return new Iterator<>() {
            private int next = bits.nextSetBit(0);
            private int last = -1;

            @Override
            public boolean hasNext() {
                return next >= 0;
            }

            @Override
            @SuppressWarnings("unchecked")
            public E next() {
                if (next < 0) {
                    throw new NoSuchElementException();
                }
                last = next;
                next = bits.nextSetBit(next + 1);
                return (E) universe[last];
            }

            @Override
            public void remove() {
                if (last < 0) {
                    throw new IllegalStateException();
                }
                bits.clear(last);
                last = -1;
            }
        };
    }

    @Override
    @SuppressWarnings("unchecked")
    public LegacyEnumSet<E> clone() {
        try {
            LegacyEnumSet<E> s = (LegacyEnumSet<E>) super.clone();
            s.bits = (BitSet) bits.clone();
            return s;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}
