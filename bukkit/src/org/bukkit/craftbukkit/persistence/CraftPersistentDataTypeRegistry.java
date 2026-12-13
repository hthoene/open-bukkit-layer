// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.persistence;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataType;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of the conversions between persistent data values and Mojang's tags (NMS
 * mode): plugins get it from {@code CraftMetaItem.DATA_TYPE_REGISTRY} or a container's {@code
 * registry} field and convert values themselves (eco). The values are primitive values of a
 * data type ({@link PersistentDataType#getPrimitiveType()}), converted as the layer's containers
 * store them.
 */
public final class CraftPersistentDataTypeRegistry {
    /** The one registry, as each Paper server has one. */
    public static final CraftPersistentDataTypeRegistry SHARED = new CraftPersistentDataTypeRegistry();

    private static final NamespacedKey KEY = new NamespacedKey("openbukkit", "value");

    public CraftPersistentDataTypeRegistry() {}

    /** A data type's primitive value as Mojang's tag. */
    public <T> net.minecraft.nbt.Tag wrap(PersistentDataType<T, ?> type, T value) {
        NmsMode.require("CraftPersistentDataTypeRegistry.wrap");
        CraftPersistentDataContainer c = new CraftPersistentDataContainer(this);
        c.set(KEY, new Primitive<>(type.getPrimitiveType()), value);
        return c.toTagCompound().get(KEY.toString());
    }

    /** Whether Mojang's tag holds a primitive value of the data type. */
    public <T> boolean isInstanceOf(PersistentDataType<T, ?> type, net.minecraft.nbt.Tag tag) {
        NmsMode.require("CraftPersistentDataTypeRegistry.isInstanceOf");
        return container(tag).has(KEY, new Primitive<>(type.getPrimitiveType()));
    }

    /** The primitive value of the data type in Mojang's tag; fails when the tag holds another type. */
    public <T, Z> T extract(PersistentDataType<T, Z> type, net.minecraft.nbt.Tag tag) {
        NmsMode.require("CraftPersistentDataTypeRegistry.extract");
        T value = container(tag).get(KEY, new Primitive<>(type.getPrimitiveType()));
        if (value == null) {
            throw new IllegalArgumentException(
                    "The tag " + tag + " is no " + type.getPrimitiveType().getSimpleName());
        }
        return value;
    }

    private CraftPersistentDataContainer container(net.minecraft.nbt.Tag tag) {
        CraftPersistentDataContainer c = new CraftPersistentDataContainer(this);
        c.put(KEY.toString(), tag);
        return c;
    }

    /** A data type that stores its primitive values as they are. */
    private record Primitive<T>(Class<T> type) implements PersistentDataType<T, T> {
        @Override
        public Class<T> getPrimitiveType() {
            return type;
        }

        @Override
        public Class<T> getComplexType() {
            return type;
        }

        @Override
        public T toPrimitive(T complex, PersistentDataAdapterContext context) {
            return complex;
        }

        @Override
        public T fromPrimitive(T primitive, PersistentDataAdapterContext context) {
            return primitive;
        }
    }
}
