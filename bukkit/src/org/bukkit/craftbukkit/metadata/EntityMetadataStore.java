// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.metadata;

import java.util.List;
import org.bukkit.entity.Entity;
import org.bukkit.metadata.MetadataStore;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.Plugin;

/**
 * Compatibility name of the server's entity metadata store ({@code CraftServer.getEntityMetadata()},
 * Citizens): the same values as the entities' own {@code getMetadata}, which keep them per entity.
 */
public final class EntityMetadataStore implements MetadataStore<Entity> {
    @Override
    public void setMetadata(Entity subject, String key, MetadataValue value) {
        subject.setMetadata(key, value);
    }

    @Override
    public List<MetadataValue> getMetadata(Entity subject, String key) {
        return subject.getMetadata(key);
    }

    @Override
    public boolean hasMetadata(Entity subject, String key) {
        return subject.hasMetadata(key);
    }

    @Override
    public void removeMetadata(Entity subject, String key, Plugin owner) {
        subject.removeMetadata(key, owner);
    }

    /** Values of plugins that are disabled stay until the entity's are removed, as with the entities' own. */
    @Override
    public void invalidateAll(Plugin owner) {}
}
