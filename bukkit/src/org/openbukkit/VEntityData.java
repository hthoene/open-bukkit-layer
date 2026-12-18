// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * The persistent data of an entity or player ({@code PersistentDataHolder}): stored by the
 * server with the entity ({@code BukkitValues}, plugin ABI {@code entity_data_*}): primitive
 * values as they are, nested containers and lists as SNBT (converted as {@link VPersistentData}
 * converts them). Read and written on the thread that owns the entity's world.
 */
public abstract class VEntityData extends org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer
        implements PersistentDataContainer, PersistentDataAdapterContext {
    private VEntity entity;

    protected VEntityData() {}

    static VEntityData of(VEntity entity) {
        VEntityData d = Impl.create(VEntityData.class);
        d.entity = entity;
        return d;
    }

    @Override
    public <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        Object p = VPersistentData.primitiveOf(key, type, value, this);
        entity.checkSession();
        int kind;
        byte[] bytes;
        switch (p) {
            case Byte b -> {
                kind = SoulCore.data_type.BYTE;
                bytes = new byte[] {b};
            }
            case Short v -> {
                kind = SoulCore.data_type.SHORT;
                bytes = le(2).putShort(v).array();
            }
            case Integer v -> {
                kind = SoulCore.data_type.INT;
                bytes = le(4).putInt(v).array();
            }
            case Long v -> {
                kind = SoulCore.data_type.LONG;
                bytes = le(8).putLong(v).array();
            }
            case Float v -> {
                kind = SoulCore.data_type.FLOAT;
                bytes = le(4).putFloat(v).array();
            }
            case Double v -> {
                kind = SoulCore.data_type.DOUBLE;
                bytes = le(8).putDouble(v).array();
            }
            case byte[] v -> {
                kind = SoulCore.data_type.BYTE_ARRAY;
                bytes = v.clone();
            }
            case String v -> {
                kind = SoulCore.data_type.STRING;
                bytes = v.getBytes(StandardCharsets.UTF_8);
            }
            case int[] v -> {
                kind = SoulCore.data_type.INT_ARRAY;
                ByteBuffer b = le(v.length * 4);
                b.asIntBuffer().put(v);
                bytes = b.array();
            }
            case long[] v -> {
                kind = SoulCore.data_type.LONG_ARRAY;
                ByteBuffer b = le(v.length * 8);
                b.asLongBuffer().put(v);
                bytes = b.array();
            }
            default -> {
                Object nbt = nested(key, type, value);
                kind = nbt instanceof java.util.Map<?, ?> ? SoulCore.data_type.COMPOUND : SoulCore.data_type.LIST;
                bytes = Snbt.write(nbt).getBytes(StandardCharsets.UTF_8);
            }
        }
        entity.write(() -> store(key, kind, bytes), "PersistentDataContainer.set");
    }

    /** Sets a value as NBT (a primitive, a compound or a list) as {@link #set} stores it. */
    private void setNbt(NamespacedKey key, Object nbt) {
        if (nbt instanceof java.util.Map<?, ?> || nbt instanceof java.util.List<?>) {
            int kind = nbt instanceof java.util.Map<?, ?> ? SoulCore.data_type.COMPOUND : SoulCore.data_type.LIST;
            byte[] bytes = Snbt.write(nbt).getBytes(StandardCharsets.UTF_8);
            entity.write(() -> store(key, kind, bytes), "PersistentDataContainer.set");
            return;
        }
        PersistentDataType<?, ?> any = switch (nbt) {
            case Byte b -> PersistentDataType.BYTE;
            case Short v -> PersistentDataType.SHORT;
            case Integer v -> PersistentDataType.INTEGER;
            case Long v -> PersistentDataType.LONG;
            case Float v -> PersistentDataType.FLOAT;
            case Double v -> PersistentDataType.DOUBLE;
            case byte[] v -> PersistentDataType.BYTE_ARRAY;
            case String v -> PersistentDataType.STRING;
            case int[] v -> PersistentDataType.INTEGER_ARRAY;
            case long[] v -> PersistentDataType.LONG_ARRAY;
            default -> throw new IllegalArgumentException("Not a persistent data value: " + nbt);
        };
        @SuppressWarnings("unchecked")
        PersistentDataType<Object, Object> type = (PersistentDataType<Object, Object>) any;
        set(key, type, nbt);
    }

    /** All values as NBT, keyed by their key's string. */
    private Map<String, Object> snapshot() {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (NamespacedKey key : getKeys()) {
            Object v = read(key);
            if (v != null) out.put(key.toString(), v instanceof Nested n ? n.nbt() : v);
        }
        return out;
    }

    @Override
    public byte[] serializeToBytes() {
        // as Paper: the compound as uncompressed binary NBT
        return BinaryNbt.write(snapshot());
    }

    @Override
    public void readFromBytes(byte[] bytes, boolean clear) throws java.io.IOException {
        Map<String, Object> nbt = VPersistentData.parse(bytes);
        if (clear) {
            for (NamespacedKey key : getKeys()) remove(key);
        }
        nbt.forEach((name, v) -> {
            NamespacedKey key = NamespacedKey.fromString(name);
            if (key != null) setNbt(key, v);
        });
    }

    @Override
    public void copyTo(PersistentDataContainer other, boolean replace) {
        VEntityKinds.notNull(other, "The target container");
        VPersistentData.fromNbt(snapshot()).copyTo(other, replace);
    }

    private int store(NamespacedKey key, int kind, byte[] bytes) {
        var s = Native.scratch();
        MemorySegment data = s.alloc(Math.max(bytes.length, 1));
        MemorySegment.copy(bytes, 0, data, JAVA_BYTE, 0, bytes.length);
        MemorySegment rec = s.alloc(SoulCore.DataValue.SIZE);
        rec.fill((byte) 0);
        rec.set(JAVA_INT, SoulCore.DataValue.kind, kind);
        rec.set(ADDRESS, SoulCore.DataValue.bytes + SoulCore.Bytes.ptr, data);
        rec.set(JAVA_LONG, SoulCore.DataValue.bytes + SoulCore.Bytes.len, bytes.length);
        return SoulEntities.set_data(Ctx.current(), s.uuid(entity.getUniqueId()), s.str(key.toString()), rec);
    }

    /** A nested container or list as NBT (a compound or a list), as an item's container holds it. */
    private static <P, C> Object nested(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        VPersistentData one = new VPersistentData();
        one.set(key, type, value);
        Object nbt = one.toNbt().get(key.toString());
        if (!(nbt instanceof java.util.Map<?, ?>) && !(nbt instanceof java.util.List<?>)) {
            throw new UnsupportedOperationException("Open Bukkit Layer: entity persistent data of type "
                    + type.getPrimitiveType().getSimpleName() + " is not stored yet");
        }
        return nbt;
    }

    /** A stored compound or list (parsed SNBT), read through a container that holds only it. */
    private record Nested(Object nbt) {
        VPersistentData holder(NamespacedKey key) {
            return VPersistentData.fromNbt(java.util.Map.of(key.toString(), nbt));
        }
    }

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    /** Entity.remove retains the server's NBT before the UUID leaves the world. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> removedValues(Map<String, Object> data) {
        Object values = data.get("BukkitValues");
        return values == null ? Map.of() : (Map<String, Object>) values;
    }

    /** The stored primitive value of a key; null when there is none. */
    private Object read(NamespacedKey key) {
        var removed = entity.removedData;
        if (removed != null) {
            synchronized (removed) {
                Object value = removedValues(removed).get(key.toString());
                return switch (value) {
                    case byte[] a -> a.clone();
                    case int[] a -> a.clone();
                    case long[] a -> a.clone();
                    case Map<?, ?> m -> new Nested(Snbt.parse(Snbt.write(m)));
                    case java.util.List<?> l -> new Nested(Snbt.parse(Snbt.write(l)));
                    case null, default -> value;
                };
            }
        }
        if (Ctx.asyncTask()) {
            // An async task (LevelledMobs' nametags): Paper reads there; the entity's world answers.
            return entity.onOwner(() -> read(key));
        }
        entity.checkSession();
        var s = Native.scratch();
        int[] kind = new int[1];
        byte[][] value = new byte[1][];
        int status = Native.forEach(
                sink -> SoulEntities.data(Ctx.current(), s.uuid(entity.getUniqueId()), s.str(key.toString()), sink),
                item -> {
                    kind[0] = item.get(JAVA_INT, SoulCore.DataValue.kind);
                    long len = item.get(JAVA_LONG, SoulCore.DataValue.bytes + SoulCore.Bytes.len);
                    value[0] = len == 0
                            ? new byte[0]
                            : item.get(ADDRESS, SoulCore.DataValue.bytes + SoulCore.Bytes.ptr)
                                    .reinterpret(len)
                                    .toArray(JAVA_BYTE);
                });
        if (status == SoulCore.status.NOT_FOUND && !getKeys().contains(key)) {
            return null;
        }
        Ctx.check(status, "PersistentDataContainer.get");
        if (value[0] == null) throw new IllegalStateException("Missing persistent data payload");
        ByteBuffer b = ByteBuffer.wrap(value[0]).order(ByteOrder.LITTLE_ENDIAN);
        return switch (kind[0]) {
            case SoulCore.data_type.BYTE -> b.get();
            case SoulCore.data_type.SHORT -> b.getShort();
            case SoulCore.data_type.INT -> b.getInt();
            case SoulCore.data_type.LONG -> b.getLong();
            case SoulCore.data_type.FLOAT -> b.getFloat();
            case SoulCore.data_type.DOUBLE -> b.getDouble();
            case SoulCore.data_type.BYTE_ARRAY -> b.array();
            case SoulCore.data_type.STRING -> new String(b.array(), StandardCharsets.UTF_8);
            case SoulCore.data_type.INT_ARRAY -> {
                int[] a = new int[b.remaining() / 4];
                b.asIntBuffer().get(a);
                yield a;
            }
            case SoulCore.data_type.LONG_ARRAY -> {
                long[] a = new long[b.remaining() / 8];
                b.asLongBuffer().get(a);
                yield a;
            }
            case SoulCore.data_type.COMPOUND, SoulCore.data_type.LIST ->
                new Nested(Snbt.parse(new String(b.array(), StandardCharsets.UTF_8)));
            default -> throw new IllegalStateException("Unknown persistent data type " + kind[0]);
        };
    }

    @Override
    public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) {
        VPersistentData.check(key, type);
        Object p = read(key);
        if (p == null) {
            return null;
        }
        if (p instanceof Nested n) {
            return n.holder(key).get(key, type);
        }
        if (!type.getPrimitiveType().isInstance(p)) {
            throw new IllegalArgumentException(
                    "The found tag instance (" + p.getClass().getSimpleName() + ") cannot store "
                            + type.getPrimitiveType().getSimpleName());
        }
        return type.fromPrimitive(type.getPrimitiveType().cast(p), this);
    }

    @Override
    public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C defaultValue) {
        if (key == null || type == null) {
            throw new IllegalArgumentException("The " + (key == null ? "key" : "type") + " cannot be null");
        }
        C v = get(key, type);
        return v == null ? defaultValue : v;
    }

    @Override
    public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) {
        VPersistentData.check(key, type);
        Object p = read(key);
        if (p instanceof Nested n) {
            return n.holder(key).has(key, type);
        }
        return p != null && type.getPrimitiveType().isInstance(p);
    }

    @Override
    public boolean has(NamespacedKey key) {
        VEntityKinds.notNull(key, "The NamespacedKey key");
        return read(key) != null;
    }

    @Override
    public void remove(NamespacedKey key) {
        entity.write(
                () -> {
                    var s = Native.scratch();
                    return SoulEntities.remove_data(Ctx.current(), s.uuid(entity.getUniqueId()), s.str(key.toString()));
                },
                "PersistentDataContainer.remove");
    }

    @Override
    public Set<NamespacedKey> getKeys() {
        var removed = entity.removedData;
        if (removed != null) {
            synchronized (removed) {
                return keys(removedValues(removed).keySet());
            }
        }
        if (Ctx.asyncTask()) {
            return entity.onOwner(this::getKeys);
        }
        var s = Native.scratch();
        entity.checkSession();
        java.util.List<String> names = new java.util.ArrayList<>();
        Ctx.check(
                Native.forEach(
                        sink -> SoulEntities.data_keys(Ctx.current(), s.uuid(entity.getUniqueId()), sink),
                        item -> names.add(Native.string(item))),
                "PersistentDataContainer.getKeys");
        return keys(names);
    }

    private static Set<NamespacedKey> keys(Iterable<String> names) {
        Set<NamespacedKey> keys = new LinkedHashSet<>();
        for (String line : names) {
            NamespacedKey k = line.isEmpty() ? null : NamespacedKey.fromString(line);
            if (k != null) {
                keys.add(k);
            }
        }
        return keys;
    }

    @Override
    public boolean isEmpty() {
        return getKeys().isEmpty();
    }

    @Override
    public int getSize() {
        return getKeys().size();
    }

    @Override
    public PersistentDataType<?, ?> getPrimitiveStorageType(Key key) {
        if (key == null) {
            throw new IllegalArgumentException("The key cannot be null");
        }
        Object p = read(new NamespacedKey(key.namespace(), key.value()));
        return switch (p) {
            case null -> null;
            case Byte b -> PersistentDataType.BYTE;
            case Short v -> PersistentDataType.SHORT;
            case Integer v -> PersistentDataType.INTEGER;
            case Long v -> PersistentDataType.LONG;
            case Float v -> PersistentDataType.FLOAT;
            case Double v -> PersistentDataType.DOUBLE;
            case byte[] v -> PersistentDataType.BYTE_ARRAY;
            case String v -> PersistentDataType.STRING;
            case int[] v -> PersistentDataType.INTEGER_ARRAY;
            case long[] v -> PersistentDataType.LONG_ARRAY;
            case Nested n when n.nbt() instanceof java.util.Map<?, ?> -> PersistentDataType.TAG_CONTAINER;
            case Nested n
            when n.nbt() instanceof java.util.List<?> l
                    && !l.isEmpty()
                    && l.getFirst() instanceof java.util.Map<?, ?> -> PersistentDataType.TAG_CONTAINER_ARRAY;
            default -> null;
        };
    }

    @Override
    public PersistentDataAdapterContext getAdapterContext() {
        // a context of its own, as Paper's (not the container itself)
        return this::newPersistentDataContainer;
    }

    @Override
    public PersistentDataContainer newPersistentDataContainer() {
        return new VPersistentData();
    }
}
