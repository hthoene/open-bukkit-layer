// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper;

import net.minecraft.server.level.ServerLevel;

/** Paper's hooks a plugin that creates worlds calls after creating one (Worlds). */
public final class FeatureHooks {
    private FeatureHooks() {}

    /** Starts ticking the entities of a new level: Soulshale ticks the entities of its worlds itself. */
    public static void tickEntityManager(ServerLevel level) {}
}
