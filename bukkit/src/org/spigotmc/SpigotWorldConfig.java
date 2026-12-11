// SPDX-License-Identifier: GPL-3.0-only
package org.spigotmc;

/**
 * Spigot's settings of one world, present in NMS mode as {@code Level.spigotConfig} of the
 * world's shadow level for plugins that read or change them by reflection. The view and
 * simulation distances and the TNT limit are the world's on Soulshale, the rest are spigot.yml's
 * defaults. Of the changes only {@link #maxTntTicksPerTick} takes effect: the server takes it
 * over as the world's {@code max-tnt-per-tick} from its next tick.
 */
public final class SpigotWorldConfig {
    /** The world's name. */
    public final String worldName;
    /** Whether the settings are logged on load. */
    public boolean verbose;
    /** How many primed TNT tick per tick, the rest waits; {@link Integer#MAX_VALUE}: no limit. */
    public int maxTntTicksPerTick = 100;
    /** The world's view distance in chunks. */
    public int viewDistance = 10;
    /** The world's simulation distance in chunks. */
    public int simulationDistance = 10;
    /** {@code entity-tracking-range} in blocks. */
    public int playerTrackingRange = 128;

    public int animalTrackingRange = 96;
    public int monsterTrackingRange = 96;
    public int miscTrackingRange = 96;
    public int displayTrackingRange = 128;
    public int otherTrackingRange = 64;
    /** Despawn times in ticks. */
    public int itemDespawnRate = 6000;

    public int arrowDespawnRate = 1200;
    public int tridentDespawnRate = 1200;
    /** Hopper timing: ticks between transfers and checks, items per transfer. */
    public int hopperTransfer = 8;

    public int hopperCheck = 1;
    public int hopperAmount = 1;
    /** Entities an entity collides with per tick. */
    public int maxCollisionsPerEntity = 8;

    public SpigotWorldConfig(String worldName) {
        this.worldName = worldName;
    }
}
