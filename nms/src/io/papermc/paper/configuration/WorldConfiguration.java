// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.configuration;

/**
 * Paper's per-world settings ({@code Level.paperConfig()}) as far as plugins read them: the
 * {@code misc} section with Paper's defaults (Worlds asks whether end credits are off). Soulshale
 * has no paper-world files; its own settings decide what these would.
 */
public class WorldConfiguration extends ConfigurationPart {
    public int version;
    public Misc misc = new Misc();

    public boolean isDefault() {
        return true;
    }

    /** Paper's {@code misc} section of a world, with Paper's defaults. */
    public class Misc extends ConfigurationPart {
        public boolean updatePathfindingOnBlockUpdate = true;
        public boolean showSignClickCommandFailureMsgsToPlayer;
        public boolean disableEndCredits;
        public boolean disableSprintInterruptionOnAttack;
        public boolean disableRelativeProjectileVelocity;
        public boolean legacyEnderPearlBehavior;
        public boolean allowRemoteEnderDragonRespawning;
    }
}
