// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.tags.CustomItemTagContainer;
import org.bukkit.inventory.meta.tags.ItemTagAdapterContext;
import org.bukkit.inventory.meta.tags.ItemTagType;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The deprecated {@link CustomItemTagContainer} of an item meta: a view of its persistent data
 * container, with each {@link ItemTagType} used as the matching {@link PersistentDataType}
 * (nested tag containers as nested persistent data containers).
 */
@SuppressWarnings("deprecation")
record VItemTags(PersistentDataContainer data) implements CustomItemTagContainer, ItemTagAdapterContext {
    /** An item tag type as a persistent data type over the same values. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T, Z> PersistentDataType<Object, Z> type(ItemTagType<T, Z> type) {
        VEntityKinds.notNull(type, "type");
        boolean nested = CustomItemTagContainer.class.isAssignableFrom(type.getPrimitiveType());
        Class<Object> primitive = nested ? (Class) PersistentDataContainer.class : (Class) type.getPrimitiveType();
        return new PersistentDataType<>() {
            @Override
            public Class<Object> getPrimitiveType() {
                return primitive;
            }

            @Override
            public Class<Z> getComplexType() {
                return type.getComplexType();
            }

            @Override
            public Object toPrimitive(Z complex, PersistentDataAdapterContext context) {
                T value = type.toPrimitive(complex, () -> new VItemTags(context.newPersistentDataContainer()));
                return nested ? ((VItemTags) value).data() : value;
            }

            @Override
            public Z fromPrimitive(Object primitive, PersistentDataAdapterContext context) {
                Object value = nested ? new VItemTags((PersistentDataContainer) primitive) : primitive;
                return type.fromPrimitive((T) value, () -> new VItemTags(context.newPersistentDataContainer()));
            }
        };
    }

    @Override
    public <T, Z> void setCustomTag(NamespacedKey key, ItemTagType<T, Z> type, Z value) {
        data.set(key, type(type), value);
    }

    @Override
    public <T, Z> boolean hasCustomTag(NamespacedKey key, ItemTagType<T, Z> type) {
        return data.has(key, type(type));
    }

    @Override
    public <T, Z> Z getCustomTag(NamespacedKey key, ItemTagType<T, Z> type) {
        return data.get(key, type(type));
    }

    @Override
    public void removeCustomTag(NamespacedKey key) {
        data.remove(key);
    }

    @Override
    public boolean isEmpty() {
        return data.isEmpty();
    }

    @Override
    public ItemTagAdapterContext getAdapterContext() {
        return this;
    }

    @Override
    public CustomItemTagContainer newTagContainer() {
        return new VItemTags(data.getAdapterContext().newPersistentDataContainer());
    }
}
