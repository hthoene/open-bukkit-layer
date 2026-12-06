// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.starlight.util;

/**
 * Paper's light saving: the version of the light it writes to chunk data ({@code
 * starlight.light_version}). The chunk data the shadow chunk map reads ({@code ChunkMap.read})
 * carries it on chunks whose light is complete, as Paper's chunks do.
 */
public final class SaveUtil {
    /** The light version Paper 26.3 writes. */
    public static final int STARLIGHT_LIGHT_VERSION = 10;

    private SaveUtil() {}

    public static int getLightVersion() {
        return STARLIGHT_LIGHT_VERSION;
    }
}
