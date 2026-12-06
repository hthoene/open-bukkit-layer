// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.io.IOException;
import java.util.Set;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * A read-only view of persistent data, as Paper hands out where its holder cannot be changed
 * through it (an item stack's, an offline player's): no {@link PersistentDataContainer}.
 */
record VPersistentDataView(PersistentDataContainerView data) implements PersistentDataContainerView {
    @Override
    public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) {
        return data.has(key, type);
    }

    @Override
    public boolean has(NamespacedKey key) {
        return data.has(key);
    }

    @Override
    public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) {
        return data.get(key, type);
    }

    @Override
    public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C fallback) {
        return data.getOrDefault(key, type, fallback);
    }

    @Override
    public PersistentDataType<?, ?> getPrimitiveStorageType(net.kyori.adventure.key.Key key) {
        return data.getPrimitiveStorageType(key);
    }

    @Override
    public Set<NamespacedKey> getKeys() {
        return data.getKeys();
    }

    @Override
    public boolean isEmpty() {
        return data.isEmpty();
    }

    @Override
    public void copyTo(PersistentDataContainer other, boolean replace) {
        data.copyTo(other, replace);
    }

    @Override
    public PersistentDataAdapterContext getAdapterContext() {
        return data.getAdapterContext();
    }

    @Override
    public byte[] serializeToBytes() throws IOException {
        return data.serializeToBytes();
    }

    @Override
    public int getSize() {
        return data.getSize();
    }

    @Override
    public String toString() {
        return data.toString();
    }
}
