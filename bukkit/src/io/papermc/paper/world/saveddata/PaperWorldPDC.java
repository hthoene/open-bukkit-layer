// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.world.saveddata;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer;

/**
 * Paper's saved data of a world's persistent data container, as plugins that create worlds use
 * it (NMS mode only). Soulshale keeps the persistent data of its worlds itself
 * ({@code World.getPersistentDataContainer()}).
 */
public final class PaperWorldPDC extends SavedData {
    public static final Codec<PaperWorldPDC> CODEC = CompoundTag.CODEC.xmap(
            tag -> {
                PaperWorldPDC pdc = new PaperWorldPDC(new org.openbukkit.VPersistentData());
                pdc.data.putAll(tag);
                return pdc;
            },
            pdc -> pdc.data.toTagCompound());
    public static final SavedDataType<PaperWorldPDC> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("paper", "world_pdc"),
            () -> new PaperWorldPDC(new org.openbukkit.VPersistentData()),
            CODEC,
            null);

    private final CraftPersistentDataContainer data;

    public PaperWorldPDC(CraftPersistentDataContainer data) {
        this.data = data;
    }

    public CraftPersistentDataContainer persistentData() {
        return data;
    }

    /** Replaces the values with those of {@code other}. */
    public void setFrom(CraftPersistentDataContainer other) {
        data.getRaw().clear();
        data.putAll(other.toTagCompound());
        setDirty();
    }
}
