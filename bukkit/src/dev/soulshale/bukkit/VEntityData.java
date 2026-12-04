// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import dev.soulshale.jvm.abi.Host;
import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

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
        Object p = type.toPrimitive(value, this);
        int kind;
        byte[] bytes;
        switch (p) {
            case Byte b -> {
                kind = Abi.data_type.BYTE;
                bytes = new byte[] {b};
            }
            case Short v -> {
                kind = Abi.data_type.SHORT;
                bytes = le(2).putShort(v).array();
            }
            case Integer v -> {
                kind = Abi.data_type.INT;
                bytes = le(4).putInt(v).array();
            }
            case Long v -> {
                kind = Abi.data_type.LONG;
                bytes = le(8).putLong(v).array();
            }
            case Float v -> {
                kind = Abi.data_type.FLOAT;
                bytes = le(4).putFloat(v).array();
            }
            case Double v -> {
                kind = Abi.data_type.DOUBLE;
                bytes = le(8).putDouble(v).array();
            }
            case byte[] v -> {
                kind = Abi.data_type.BYTE_ARRAY;
                bytes = v.clone();
            }
            case String v -> {
                kind = Abi.data_type.STRING;
                bytes = v.getBytes(StandardCharsets.UTF_8);
            }
            case int[] v -> {
                kind = Abi.data_type.INT_ARRAY;
                ByteBuffer b = le(v.length * 4);
                b.asIntBuffer().put(v);
                bytes = b.array();
            }
            case long[] v -> {
                kind = Abi.data_type.LONG_ARRAY;
                ByteBuffer b = le(v.length * 8);
                b.asLongBuffer().put(v);
                bytes = b.array();
            }
            default -> {
                Object nbt = nested(key, type, value);
                kind = nbt instanceof java.util.Map<?, ?> ? Abi.data_type.COMPOUND : Abi.data_type.LIST;
                bytes = Snbt.write(nbt).getBytes(StandardCharsets.UTF_8);
            }
        }
        var s = Native.scratch();
        MemorySegment data = s.alloc(Math.max(bytes.length, 1));
        MemorySegment.copy(bytes, 0, data, JAVA_BYTE, 0, bytes.length);
        MemorySegment rec = s.alloc(Abi.Bytes.SIZE);
        rec.set(ADDRESS, Abi.Bytes.ptr, data);
        rec.set(JAVA_LONG, Abi.Bytes.len, bytes.length);
        int status = Host.entity_data_set(Ctx.current(), entity.worldId(), s.uuid(entity.getUniqueId()), s.str(key.toString()),
                kind, rec);
        if (!deferred(status, () -> set(key, type, value))) {
            Ctx.check(status, "PersistentDataContainer.set");
        }
    }

    /**
     * A write the running callback may not make (a {@code CreatureSpawnEvent}, which sees its
     * world read-only): Paper allows it, so it is made on the world's owner right after.
     */
    private boolean deferred(int status, Runnable write) {
        if (status != Abi.status.WRONG_OWNER || Ctx.current().address() == 0) {
            return false;
        }
        Layer.server.scheduler.onWorld(entity.worldId(), write);
        return true;
    }

    /** A nested container or list as NBT (a compound or a list), as an item's container holds it. */
    private static <P, C> Object nested(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        VPersistentData one = new VPersistentData();
        one.set(key, type, value);
        Object nbt = one.toNbt().get(key.toString());
        if (!(nbt instanceof java.util.Map<?, ?>) && !(nbt instanceof java.util.List<?>)) {
            throw new UnsupportedOperationException(
                    "Soulshale: entity persistent data of type " + type.getPrimitiveType().getSimpleName() + " is not stored yet");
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

    /** The stored primitive value of a key; null when there is none. */
    private Object read(NamespacedKey key) {
        if (Ctx.current().address() == 0 && Thread.currentThread() instanceof VScheduler.AsyncThread) {
            // An async task (LevelledMobs' nametags): Paper reads there; the entity's world answers.
            return Layer.server.scheduler.onWorldAndWait(entity.worldId(), () -> read(key));
        }
        var s = Native.scratch();
        MemorySegment kind = s.alloc(4);
        int status = Host.entity_data_get(Ctx.current(), entity.worldId(), s.uuid(entity.getUniqueId()), s.str(key.toString()),
                kind, Native.sink(s));
        if (status == Abi.status.NOT_FOUND) {
            return null;
        }
        Ctx.check(status, "PersistentDataContainer.get");
        ByteBuffer b = ByteBuffer.wrap(Native.sunkBytes()).order(ByteOrder.LITTLE_ENDIAN);
        return switch (kind.get(JAVA_INT, 0)) {
            case Abi.data_type.BYTE -> b.get();
            case Abi.data_type.SHORT -> b.getShort();
            case Abi.data_type.INT -> b.getInt();
            case Abi.data_type.LONG -> b.getLong();
            case Abi.data_type.FLOAT -> b.getFloat();
            case Abi.data_type.DOUBLE -> b.getDouble();
            case Abi.data_type.BYTE_ARRAY -> b.array();
            case Abi.data_type.STRING -> new String(b.array(), StandardCharsets.UTF_8);
            case Abi.data_type.INT_ARRAY -> {
                int[] a = new int[b.remaining() / 4];
                b.asIntBuffer().get(a);
                yield a;
            }
            case Abi.data_type.LONG_ARRAY -> {
                long[] a = new long[b.remaining() / 8];
                b.asLongBuffer().get(a);
                yield a;
            }
            case Abi.data_type.COMPOUND, Abi.data_type.LIST -> new Nested(Snbt.parse(new String(b.array(), StandardCharsets.UTF_8)));
            default -> null;
        };
    }

    @Override
    public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) {
        Object p = read(key);
        if (p == null) {
            return null;
        }
        if (p instanceof Nested n) {
            return n.holder(key).get(key, type);
        }
        if (!type.getPrimitiveType().isInstance(p)) {
            throw new IllegalArgumentException("The found tag instance (" + p.getClass().getSimpleName()
                    + ") cannot store " + type.getPrimitiveType().getSimpleName());
        }
        return type.fromPrimitive(type.getPrimitiveType().cast(p), this);
    }

    @Override
    public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C defaultValue) {
        C v = get(key, type);
        return v == null ? defaultValue : v;
    }

    @Override
    public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) {
        Object p = read(key);
        if (p instanceof Nested n) {
            return n.holder(key).has(key, type);
        }
        return p != null && type.getPrimitiveType().isInstance(p);
    }

    @Override
    public boolean has(NamespacedKey key) {
        return read(key) != null;
    }

    @Override
    public void remove(NamespacedKey key) {
        var s = Native.scratch();
        int status = Host.entity_data_remove(Ctx.current(), entity.worldId(), s.uuid(entity.getUniqueId()), s.str(key.toString()));
        if (!deferred(status, () -> remove(key))) {
            Ctx.check(status, "PersistentDataContainer.remove");
        }
    }

    @Override
    public Set<NamespacedKey> getKeys() {
        var s = Native.scratch();
        Ctx.check(Host.entity_data_keys(Ctx.current(), entity.worldId(), s.uuid(entity.getUniqueId()), Native.sink(s)),
                "PersistentDataContainer.getKeys");
        Set<NamespacedKey> keys = new LinkedHashSet<>();
        for (String line : Native.sunk().split("\n")) {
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
            case Nested n when n.nbt() instanceof java.util.List<?> l && !l.isEmpty() && l.getFirst() instanceof java.util.Map<?, ?> ->
                    PersistentDataType.TAG_CONTAINER_ARRAY;
            default -> null;
        };
    }

    @Override
    public PersistentDataAdapterContext getAdapterContext() {
        return this;
    }

    @Override
    public PersistentDataContainer newPersistentDataContainer() {
        return new VPersistentData();
    }
}
