// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.NamespacedKey;
import org.bukkit.block.TileState;

/**
 * The state of a block with a block entity, as Bukkit's {@link TileState}: its persistent data
 * ({@code PublicBukkitValues} of the block entity's data) is read on first use and, like
 * Paper's snapshot, written back on {@link #update}.
 */
public abstract class VTileState extends VBlockState implements TileState {
    static final String KEY = "PublicBukkitValues";

    private VPersistentData data;
    /** Values under keys that are no namespaced key (other tools write them); written back as they were. */
    private Map<String, Object> foreign = Map.of();

    protected VTileState(VWorld world, int x, int y, int z, int state) {
        super(world, x, y, z, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer getPersistentDataContainer() {
        if (data == null) {
            Map<String, Object> stored = Map.of();
            String snbt = NativeAccess.blockEntity(world, x, y, z);
            if (snbt != null && Snbt.compound(snbt).get(KEY) instanceof Map<?, ?> m) {
                stored = (Map<String, Object>) m;
            }
            data = VPersistentData.fromNbt(stored);
            Map<String, Object> other = new LinkedHashMap<>();
            stored.forEach((k, v) -> {
                if (NamespacedKey.fromString(k) == null) {
                    other.put(k, v);
                }
            });
            foreign = other;
        }
        return data;
    }

    @Override
    public boolean isSnapshot() {
        return true;
    }

    @Override
    public boolean update(boolean force, boolean applyPhysics) {
        if (!super.update(force, applyPhysics)) {
            return false;
        }
        if (data != null) {
            Map<String, Object> values = new LinkedHashMap<>(foreign);
            values.putAll(data.toNbt());
            NativeAccess.mergeBlockEntity(world, x, y, z, Snbt.write(Map.of(KEY, values)));
        }
        return true;
    }
}
