// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

/** One value of a {@link WrappedDataWatcher}: its index, serializer and value. */
public final class WrappedWatchableObject extends AbstractWrapper {
    private final WrappedDataValue data;
    private boolean dirty = true;

    /** A watchable object, or an entity data value of a packet as one. */
    public WrappedWatchableObject(Object handle) {
        super(WrappedWatchableObject.class);
        this.data = handle instanceof WrappedWatchableObject other ? copy(other.data) : new WrappedDataValue(handle);
        this.handle = this;
    }

    /** A value without a serializer. */
    public WrappedWatchableObject(int index, Object value) {
        this(new WrappedDataValue(index, null, value));
    }

    public WrappedWatchableObject(WrappedDataWatcher.WrappedDataWatcherObject watcherObject, Object value) {
        this(new WrappedDataValue(watcherObject.getIndex(), watcherObject.getSerializer(), value));
    }

    private static WrappedDataValue copy(WrappedDataValue v) {
        return new WrappedDataValue(v.getIndex(), v.getSerializer(), v.getValue());
    }

    /** The entity data value a packet holds: Mojang's in NMS mode. */
    @Override
    public Object getHandle() {
        return data.getHandle();
    }

    @Override
    public Class<?> getHandleType() {
        return data.getHandleType();
    }

    WrappedDataValue toDataValue() {
        return copy(data);
    }

    public WrappedDataWatcher.WrappedDataWatcherObject getWatcherObject() {
        return new WrappedDataWatcher.WrappedDataWatcherObject(data.getIndex(), data.getSerializer());
    }

    public int getIndex() {
        return data.getIndex();
    }

    public Object getValue() {
        return data.getValue();
    }

    /** The value with the handles of its wrappers. */
    public Object getRawValue() {
        return data.getRawValue();
    }

    public void setValue(Object value) {
        setValue(value, true);
    }

    public void setValue(Object value, boolean updateClient) {
        data.setValue(value);
        if (updateClient) {
            setDirtyState(true);
        }
    }

    public boolean getDirtyState() {
        return dirty;
    }

    public void setDirtyState(boolean dirty) {
        this.dirty = dirty;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedWatchableObject w && w.data.equals(data) && w.dirty == dirty;
    }

    @Override
    public int hashCode() {
        return data.hashCode();
    }

    @Override
    public String toString() {
        return "DataWatcherItem[object=" + getWatcherObject() + ", value=" + getValue() + ", dirty=" + dirty + "]";
    }
}
