// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.block.bed;

import net.kyori.adventure.text.Component;
import org.jspecify.annotations.Nullable;

/**
 * The {@link BedEnterProblem} constants: Vanilla's {@code BedSleepingProblem}s with the message
 * the game shows for them (none for an explosion or another problem).
 */
public final class OpenBukkitBedEnterActions implements BedEnterActionBridge {
    /** A reason a player cannot sleep, with its message. */
    record Problem(String name, @Nullable Component errorMessage) implements BedEnterProblem {
        @Override
        public String toString() {
            return name;
        }
    }

    @Override
    public BedEnterProblem createTooFarAwayProblem() {
        return new Problem("TOO_FAR_AWAY", Component.translatable("block.minecraft.bed.too_far_away"));
    }

    @Override
    public BedEnterProblem createObstructedProblem() {
        return new Problem("OBSTRUCTED", Component.translatable("block.minecraft.bed.obstructed"));
    }

    @Override
    public BedEnterProblem createNotSafeProblem() {
        return new Problem("NOT_SAFE", Component.translatable("block.minecraft.bed.not_safe"));
    }

    @Override
    public BedEnterProblem createExplosionProblem() {
        return new Problem("EXPLOSION", null);
    }

    @Override
    public BedEnterProblem createOtherProblem() {
        return new Problem("OTHER", null);
    }
}
