// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.google.common.collect.ImmutableMap;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.MojangValues;
import org.openbukkit.compat.protocollib.Handles;

/**
 * Entity metadata values by index, and the serializers of their types. It is a collection of its
 * own: packets take it as {@link #toDataValueCollection}. The metadata of a living entity is not
 * available on Soulshale.
 */
public class WrappedDataWatcher implements Iterable<WrappedWatchableObject> {
    private final Map<Integer, WrappedWatchableObject> entries = new HashMap<>();
    private Entity entity;

    public WrappedDataWatcher() {}

    public WrappedDataWatcher(List<WrappedWatchableObject> objects) {
        objects.forEach(o -> entries.put(o.getIndex(), o));
    }

    /** Another data watcher's objects. */
    public WrappedDataWatcher(Object handle) {
        if (!(handle instanceof WrappedDataWatcher other)) {
            throw unsupported();
        }
        other.entries.forEach((index, o) -> entries.put(index, new WrappedWatchableObject(o)));
        this.entity = other.entity;
    }

    public WrappedDataWatcher(Entity entity) {
        throw unsupported();
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException("Open Bukkit Layer: a WrappedDataWatcher cannot read an entity's"
                + " metadata; use its WrappedDataValue lists (ENTITY_METADATA)");
    }

    public static WrappedDataWatcher getEntityWatcher(Entity entity) {
        return new WrappedDataWatcher(entity);
    }

    public Object getHandle() {
        return this;
    }

    public Entity getEntity() {
        return entity;
    }

    public void setEntity(Entity entity) {
        this.entity = entity;
    }

    public Map<Integer, WrappedWatchableObject> asMap() {
        return ImmutableMap.copyOf(entries);
    }

    public Set<Integer> getIndexes() {
        return entries.keySet();
    }

    public Set<Integer> indexSet() {
        return entries.keySet();
    }

    public List<WrappedWatchableObject> getWatchableObjects() {
        return new ArrayList<>(entries.values());
    }

    @Override
    public Iterator<WrappedWatchableObject> iterator() {
        return entries.values().iterator();
    }

    /** The values as a metadata packet takes them. */
    public List<WrappedDataValue> toDataValueCollection() {
        List<WrappedDataValue> out = new ArrayList<>(entries.size());
        entries.values().forEach(o -> out.add(o.toDataValue()));
        return out;
    }

    public int size() {
        return entries.size();
    }

    public boolean hasIndex(int index) {
        return entries.containsKey(index);
    }

    public WrappedWatchableObject getWatchableObject(int index) {
        return entries.get(index);
    }

    public WrappedWatchableObject removeObject(int index) {
        return remove(index);
    }

    public WrappedWatchableObject remove(int index) {
        return entries.remove(index);
    }

    public void clear() {
        entries.clear();
    }

    public Object getObject(int index) {
        WrappedWatchableObject o = entries.get(index);
        return o == null ? null : o.getValue();
    }

    public Object getObject(WrappedDataWatcherObject object) {
        return getObject(object.getIndex());
    }

    public void setObject(int index, Object value) {
        setObject(index, value, false);
    }

    /** A new value of an index that has one. */
    public void setObject(int index, Object value, boolean update) {
        if (!hasIndex(index)) {
            throw new IllegalArgumentException("You cannot register objects without a watcher object!");
        }
        entries.get(index).setValue(value, update);
    }

    public void setObject(int index, Serializer serializer, Object value) {
        setObject(index, serializer, value, false);
    }

    public void setObject(int index, Serializer serializer, Object value, boolean update) {
        setObject(new WrappedDataWatcherObject(index, serializer), value, update);
    }

    public void setObject(int index, WrappedWatchableObject value) {
        setObject(index, value, false);
    }

    public void setObject(int index, WrappedWatchableObject value, boolean update) {
        setObject(index, value.getRawValue(), update);
    }

    public void setObject(WrappedDataWatcherObject object, WrappedWatchableObject value) {
        setObject(object, value, false);
    }

    public void setObject(WrappedDataWatcherObject object, WrappedWatchableObject value, boolean update) {
        setObject(object, value.getRawValue(), update);
    }

    public void setObject(WrappedDataWatcherObject object, Object value) {
        setObject(object, value, false);
    }

    public void setObject(WrappedDataWatcherObject object, Object value, boolean update) {
        WrappedWatchableObject old = entries.get(object.getIndex());
        if (old != null) {
            old.setValue(value, update);
            return;
        }
        WrappedWatchableObject added = new WrappedWatchableObject(object, value);
        added.setDirtyState(update);
        entries.put(object.getIndex(), added);
    }

    public Byte getByte(int index) {
        return (Byte) getObject(index);
    }

    public void setByte(int index, byte value, boolean update) {
        setObject(index, Registry.get(Byte.class), value, update);
    }

    public Integer getInteger(int index) {
        return (Integer) getObject(index);
    }

    public void setInteger(int index, Integer value, boolean update) {
        setObject(index, Registry.get(Integer.class), value, update);
    }

    public Long getLong(int index) {
        return (Long) getObject(index);
    }

    public void setLong(int index, Long value, boolean update) {
        setObject(index, Registry.get(Long.class), value, update);
    }

    public Float getFloat(int index) {
        return (Float) getObject(index);
    }

    public void setFloat(int index, Float value, boolean update) {
        setObject(index, Registry.get(Float.class), value, update);
    }

    public String getString(int index) {
        return (String) getObject(index);
    }

    public void setString(int index, String value, boolean update) {
        setObject(index, Registry.get(String.class), value, update);
    }

    public Boolean getBoolean(int index) {
        return (Boolean) getObject(index);
    }

    public void setBoolean(int index, Boolean value, boolean update) {
        setObject(index, Registry.get(Boolean.class), value, update);
    }

    public WrappedChatComponent getChatComponent(int index) {
        return (WrappedChatComponent) getObject(index);
    }

    public void setChatComponent(int index, WrappedChatComponent value, boolean update) {
        setObject(index, Registry.getChatComponentSerializer(false), value, update);
    }

    @SuppressWarnings("unchecked")
    public Optional<WrappedChatComponent> getOptionalChatComponent(int index) {
        return (Optional<WrappedChatComponent>) getObject(index);
    }

    public void setOptionalChatComponent(int index, Optional<WrappedChatComponent> value, boolean update) {
        setObject(index, Registry.getChatComponentSerializer(true), value, update);
    }

    public ItemStack getItemStack(int index) {
        return (ItemStack) getObject(index);
    }

    public void setItemStack(int index, ItemStack value, boolean update) {
        setObject(index, Registry.getItemStackSerializer(false), value, update);
    }

    public BlockPosition getPosition(int index) {
        return (BlockPosition) getObject(index);
    }

    public void setPosition(int index, BlockPosition value, boolean update) {
        setObject(index, Registry.getBlockPositionSerializer(false), value, update);
    }

    @SuppressWarnings("unchecked")
    public Optional<BlockPosition> getOptionalPosition(int index) {
        return (Optional<BlockPosition>) getObject(index);
    }

    public void setOptionalPosition(int index, Optional<BlockPosition> value, boolean update) {
        setObject(index, Registry.getBlockPositionSerializer(true), value, update);
    }

    public EnumWrappers.Direction getDirection(int index) {
        return (EnumWrappers.Direction) getObject(index);
    }

    public void setDirection(int index, EnumWrappers.Direction value, boolean update) {
        setObject(index, Registry.getDirectionSerializer(), value, update);
    }

    @SuppressWarnings("unchecked")
    public Optional<UUID> getOptionalUUID(int index) {
        return (Optional<UUID>) getObject(index);
    }

    public void setOptionalUUID(int index, Optional<UUID> value, boolean update) {
        setObject(index, Registry.getUUIDSerializer(true), value, update);
    }

    public WrappedBlockData getBlockState(int index) {
        return (WrappedBlockData) getObject(index);
    }

    public void setBlockState(int index, WrappedBlockData value, boolean update) {
        setObject(index, Registry.getBlockDataSerializer(false), value, update);
    }

    @SuppressWarnings("unchecked")
    public Optional<WrappedBlockData> getOptionalBlockState(int index) {
        return (Optional<WrappedBlockData>) getObject(index);
    }

    public void setOptionalBlockState(int index, Optional<WrappedBlockData> value, boolean update) {
        setObject(index, Registry.getBlockDataSerializer(true), value, update);
    }

    @SuppressWarnings("unchecked")
    public Optional<Integer> getOptionalInteger(int index) {
        return (Optional<Integer>) getObject(index);
    }

    public void setOptionalInteger(int index, Optional<Integer> value, boolean update) {
        setObject(index, Registry.get(Integer.class, true), value, update);
    }

    public EnumWrappers.EntityPose getPose(int index) {
        return (EnumWrappers.EntityPose) getObject(index);
    }

    public void setPose(int index, EnumWrappers.EntityPose value, boolean update) {
        setObject(index, Registry.get(EnumWrappers.EntityPose.class), value, update);
    }

    public WrappedDataWatcher deepClone() {
        return new WrappedDataWatcher((Object) this);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedDataWatcher w && w.entries.equals(entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    @Override
    public String toString() {
        return "WrappedDataWatcher[objects=" + entries.values() + "]";
    }

    /** The type of a metadata value; outside NMS mode its handle is the serializer's network id. */
    public static class Serializer extends AbstractWrapper {
        private final Type type;
        private final boolean optional;

        public Serializer(Class<?> type, Object handle, boolean optional) {
            this((Type) type, handle, optional);
        }

        public Serializer(Type type, Object handle, boolean optional) {
            super(Integer.class);
            this.type = type;
            this.optional = optional;
            this.handle = networkId(handle);
        }

        /** Mojang's serializer in NMS mode. */
        @Override
        public Object getHandle() {
            return handle instanceof Integer id ? Handles.or(MojangValues.serializer(id), handle) : handle;
        }

        @Override
        public Class<?> getHandleType() {
            return Handles.type(MojangValues.Kind.SERIALIZER, handleType);
        }

        private static Object networkId(Object handle) {
            return Handles.is(handle, MojangValues.Kind.SERIALIZER)
                    ? (Object) MojangValues.serializerId(handle)
                    : handle;
        }

        /** The serializer's network id. */
        public int id() {
            return (Integer) handle;
        }

        public Class<?> getType() {
            return type instanceof Class<?> c ? c : Object.class;
        }

        public Type getGenericType() {
            return type;
        }

        public boolean isOptional() {
            return optional;
        }

        @Override
        public String toString() {
            return "Serializer[type=" + type + ", id=" + handle + ", optional=" + optional + "]";
        }
    }

    /** The serializers of the protocol, by value type. */
    public static class Registry {
        private static final Serializer[] BY_ID = new Serializer[64];

        static {
            add(0, Byte.class, false);
            add(1, Integer.class, false);
            add(2, Long.class, false);
            add(3, Float.class, false);
            add(4, String.class, false);
            add(5, WrappedChatComponent.class, false);
            add(6, WrappedChatComponent.class, true);
            add(7, ItemStack.class, false);
            add(8, Boolean.class, false);
            add(9, float[].class, false);
            add(10, BlockPosition.class, false);
            add(11, BlockPosition.class, true);
            add(12, EnumWrappers.Direction.class, false);
            add(13, UUID.class, true);
            add(14, WrappedBlockData.class, false);
            add(15, WrappedBlockData.class, true);
            add(19, Integer.class, true);
            add(20, EnumWrappers.EntityPose.class, false);
            add(39, org.openbukkit.compat.protocollib.Joml.VECTOR, false);
            add(40, org.openbukkit.compat.protocollib.Joml.QUATERNION, false);
        }

        public Registry() {}

        private static void add(int id, Class<?> type, boolean optional) {
            BY_ID[id] = new Serializer(type, id, optional);
        }

        /** The serializer of a network id; null for one Soulshale does not decode. */
        public static Serializer byId(int id) {
            return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
        }

        public static Serializer get(Class<?> type) {
            return get(type, false);
        }

        public static Serializer get(Type type) {
            return get(type, false);
        }

        public static Serializer get(Class<?> type, boolean optional) {
            return get((Type) type, optional);
        }

        public static Serializer get(Type type, boolean optional) {
            Class<?> c = type instanceof Class<?> k ? k : Object.class;
            if (c == Optional.class) {
                throw new IllegalArgumentException("Use get(type, true) for optional values");
            }
            for (Serializer s : BY_ID) {
                if (s != null && s.isOptional() == optional && s.getType().isAssignableFrom(box(c))) {
                    return s;
                }
            }
            throw new IllegalArgumentException("No serializer found for " + type + (optional ? " (optional)" : ""));
        }

        private static Class<?> box(Class<?> c) {
            if (c == byte.class) {
                return Byte.class;
            }
            if (c == int.class) {
                return Integer.class;
            }
            if (c == long.class) {
                return Long.class;
            }
            if (c == float.class) {
                return Float.class;
            }
            if (c == boolean.class) {
                return Boolean.class;
            }
            return c;
        }

        public static Serializer fromHandle(Object handle) {
            Serializer s = Serializer.networkId(handle) instanceof Integer id ? byId(id) : null;
            if (s == null) {
                throw new IllegalArgumentException("Unknown serializer " + handle);
            }
            return s;
        }

        public static Serializer getChatComponentSerializer() {
            return getChatComponentSerializer(false);
        }

        public static Serializer getChatComponentSerializer(boolean optional) {
            return BY_ID[optional ? 6 : 5];
        }

        public static Serializer getItemStackSerializer(boolean optional) {
            return BY_ID[7];
        }

        public static Serializer getBlockDataSerializer(boolean optional) {
            return BY_ID[optional ? 15 : 14];
        }

        public static Serializer getVectorSerializer() {
            return BY_ID[9];
        }

        public static Serializer getBlockPositionSerializer(boolean optional) {
            return BY_ID[optional ? 11 : 10];
        }

        public static Serializer getDirectionSerializer() {
            return BY_ID[12];
        }

        public static Serializer getUUIDSerializer(boolean optional) {
            return BY_ID[13];
        }
    }

    /** An index and serializer of a metadata value. */
    public static class WrappedDataWatcherObject {
        private final int index;
        private final Serializer serializer;

        public WrappedDataWatcherObject(Object handle) {
            if (!Handles.is(handle, MojangValues.Kind.ACCESSOR)) {
                throw new UnsupportedOperationException("Open Bukkit Layer: data watcher objects have no handle");
            }
            int[] accessor = MojangValues.readAccessor(handle);
            this.index = accessor[0];
            this.serializer = Registry.byId(accessor[1]);
        }

        public WrappedDataWatcherObject(int index, Serializer serializer) {
            this.index = index;
            this.serializer = serializer;
        }

        public int getIndex() {
            return index;
        }

        public Serializer getSerializer() {
            return serializer;
        }

        public void checkSerializer() {
            if (serializer == null) {
                throw new IllegalStateException("No serializer");
            }
        }

        /** Mojang's accessor in NMS mode. */
        public Object getHandle() {
            return serializer == null ? this : Handles.or(MojangValues.accessor(index, serializer.id()), this);
        }

        public Class<?> getHandleType() {
            return Handles.type(MojangValues.Kind.ACCESSOR, WrappedDataWatcherObject.class);
        }

        @Override
        public String toString() {
            return "DataWatcherObject[index=" + index + ", serializer=" + serializer + "]";
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof WrappedDataWatcherObject w
                    && w.index == index
                    && java.util.Objects.equals(w.serializer, serializer);
        }

        @Override
        public int hashCode() {
            return index * 31 + java.util.Objects.hashCode(serializer);
        }
    }
}
