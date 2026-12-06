// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.common.util;

import net.minecraft.world.level.LevelHeightAccessor;

/**
 * Paper's section numbers of a level: light sections reach one section below and above the
 * block sections (light flows in from there).
 */
public final class WorldUtil {
    private WorldUtil() {}

    public static int getMinSection(LevelHeightAccessor level) {
        return level.getMinSectionY();
    }

    public static int getMaxSection(LevelHeightAccessor level) {
        return level.getMaxSectionY();
    }

    public static int getMinLightSection(LevelHeightAccessor level) {
        return getMinSection(level) - 1;
    }

    public static int getMaxLightSection(LevelHeightAccessor level) {
        return getMaxSection(level) + 1;
    }

    public static int getTotalSections(LevelHeightAccessor level) {
        return getMaxSection(level) - getMinSection(level) + 1;
    }

    public static int getTotalLightSections(LevelHeightAccessor level) {
        return getMaxLightSection(level) - getMinLightSection(level) + 1;
    }
}
