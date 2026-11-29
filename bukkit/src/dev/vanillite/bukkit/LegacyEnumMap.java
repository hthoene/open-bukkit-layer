// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import java.util.AbstractMap;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Stands in for {@link EnumMap} in plugins built against an older API that key enum maps by
 * former enums ({@link LegacyEnums}): {@code EnumMap} only takes real enums. Same constructors as
 * {@code EnumMap}; keys in ordinal order. Real enum keys use an {@code EnumMap} inside.
 */
public class LegacyEnumMap<K, V> extends AbstractMap<K, V> implements Cloneable {
    private final Class<?> type;
    private Map<K, V> map;

    public LegacyEnumMap(Class<K> type) {
        this.type = type;
        this.map = empty(type);
    }

    public LegacyEnumMap(LegacyEnumMap<K, ? extends V> m) {
        this.type = m.type;
        this.map = copy(m.type, m.map);
    }

    @SuppressWarnings("unchecked")
    public LegacyEnumMap(Map<K, ? extends V> m) {
        if (m instanceof LegacyEnumMap<K, ? extends V> l) {
            this.type = l.type;
            this.map = copy(l.type, l.map);
            return;
        }
        if (m.isEmpty()) {
            throw new IllegalArgumentException("Specified map is empty");
        }
        this.type = LegacyEnums.getDeclaringClass(m.keySet().iterator().next());
        this.map = copy(type, m);
        for (K k : map.keySet()) {
            check(k);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <K, V> Map<K, V> empty(Class<?> type) {
        if (type.isEnum()) {
            return new EnumMap(type);
        }
        LegacyEnums.universe(type);
        return new TreeMap<>(Comparator.comparingInt(LegacyEnums::ordinal));
    }

    private static <K, V> Map<K, V> copy(Class<?> type, Map<K, ? extends V> from) {
        Map<K, V> m = empty(type);
        m.putAll(from);
        return m;
    }

    private Object check(Object k) {
        if (k == null) {
            throw new NullPointerException();
        }
        if (!type.isInstance(k)) {
            throw new ClassCastException(k.getClass() + " != " + type);
        }
        return k;
    }

    private boolean valid(Object k) {
        return k != null && type.isInstance(k);
    }

    @Override
    public int size() {
        return map.size();
    }

    @Override
    public boolean containsKey(Object key) {
        return valid(key) && map.containsKey(key);
    }

    @Override
    public boolean containsValue(Object value) {
        return map.containsValue(value);
    }

    @Override
    public V get(Object key) {
        return valid(key) ? map.get(key) : null;
    }

    @Override
    public V put(K key, V value) {
        check(key);
        return map.put(key, value);
    }

    @Override
    public V remove(Object key) {
        return valid(key) ? map.remove(key) : null;
    }

    @Override
    public void clear() {
        map.clear();
    }

    @Override
    public Set<K> keySet() {
        return map.keySet();
    }

    @Override
    public Collection<V> values() {
        return map.values();
    }

    @Override
    public Set<Map.Entry<K, V>> entrySet() {
        return map.entrySet();
    }

    @Override
    @SuppressWarnings("unchecked")
    public LegacyEnumMap<K, V> clone() {
        try {
            LegacyEnumMap<K, V> m = (LegacyEnumMap<K, V>) super.clone();
            m.map = copy(type, map);
            return m;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}
