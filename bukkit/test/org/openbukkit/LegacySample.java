// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import org.bukkit.Material;
import org.bukkit.block.Block;

/** Code as a plugin without api-version has it; the self test loads it rewritten ({@link LegacyMaterialCalls}). */
public final class LegacySample {
    private LegacySample() {}

    /** What the plugin sees of a block of red wool; sets it to stone. */
    public static String run(Block block) {
        Material type = block.getType();
        int kind = switch (type) {
            case STONE -> 1;
            case DIRT -> 2;
            default -> 3;
        };
        block.setType(Material.STONE);
        return type.name() + " " + kind + " " + Material.STONE.name() + " " + Material.values().length + " "
                + Material.valueOf("WOOL").name() + " "
                + Material.matchMaterial("35").name() + " " + Material.DIRT.ordinal();
    }
}
