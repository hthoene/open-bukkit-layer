// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.starlight.light;

import net.minecraft.world.level.chunk.DataLayer;

/**
 * The light of one chunk section as Paper keeps it per chunk ({@code
 * ChunkAccess.starlight$getBlockNibbles()}): 2048 bytes of nibbles, or none when the section has
 * no light data. Plugins that write chunk packets themselves read it (some through the field
 * {@code storageVisible}).
 */
public final class SWMRNibbleArray {
    public static final int ARRAY_SIZE = 2048;

    /** The nibbles, null when the section has no light data. */
    private final byte[] storageVisible;

    /** A section without light data. */
    public SWMRNibbleArray() {
        this(null);
    }

    /** A section with these nibbles (2048 bytes, kept), or without light data for null. */
    public SWMRNibbleArray(byte[] bytes) {
        if (bytes != null && bytes.length != ARRAY_SIZE) {
            throw new IllegalArgumentException("light data of " + bytes.length + " bytes, not " + ARRAY_SIZE);
        }
        this.storageVisible = bytes;
    }

    /** Whether the section has light data. */
    public boolean isInitialisedVisible() {
        return storageVisible != null;
    }

    /** Whether the section has no light data. */
    public boolean isNullNibbleVisible() {
        return storageVisible == null;
    }

    /** The light as Mojang's nibble array (a copy); null without light data. */
    public DataLayer toVanillaNibble() {
        return storageVisible == null ? null : new DataLayer(storageVisible.clone());
    }
}
