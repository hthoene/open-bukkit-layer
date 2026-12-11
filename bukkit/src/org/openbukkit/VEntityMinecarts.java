// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static org.openbukkit.VEntityKinds.b;
import static org.openbukkit.VEntityKinds.floatOf;
import static org.openbukkit.VEntityKinds.integer;
import static org.openbukkit.VEntityKinds.merge;
import static org.openbukkit.VEntityKinds.nbt;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.minecart.CommandMinecart;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.PoweredMinecart;

/** The entity kinds of minecarts ({@link VEntityObjects} registers them). */
final class VEntityMinecarts {
    private VEntityMinecarts() {}

    // ----- Minecarts

    /** The block a minecart type shows without a display block of its own. */
    static BlockData defaultDisplay(Entity e) {
        String type = e.getType().getKey().getKey();
        Material m = type.endsWith("_minecart")
                ? Material.matchMaterial(type.substring(0, type.length() - "_minecart".length()))
                : null;
        return Bukkit.createBlockData(m != null && m.isBlock() ? m : Material.AIR);
    }

    public interface KMinecart extends Minecart {
        @Override
        default BlockData getDisplayBlockData() {
            BlockData d = VEntityKinds.blockData(nbt(this).get("DisplayState"));
            return d == null ? defaultDisplay(this) : d;
        }

        @Override
        default void setDisplayBlockData(BlockData data) {
            if (data == null) {
                VEntityKinds.noRemove(this, "DisplayState", "a minecart's display block");
                return;
            }
            merge(this, "DisplayState", VEntityKinds.blockDataNbt(data));
        }

        /** The display block as legacy {@code MaterialData}. */
        @Override
        @SuppressWarnings("deprecation")
        default org.bukkit.material.MaterialData getDisplayBlock() {
            return LegacyMaterials.data(getDisplayBlockData());
        }

        @Override
        @SuppressWarnings("deprecation")
        default void setDisplayBlock(org.bukkit.material.MaterialData material) {
            setDisplayBlockData(
                    material == null ? null : LegacyMaterials.blockData(material.getItemType(), material.getData()));
        }

        @Override
        default int getDisplayBlockOffset() {
            return integer(this, "DisplayOffset", this instanceof HopperMinecart ? 1 : 6);
        }

        @Override
        default void setDisplayBlockOffset(int offset) {
            merge(this, "DisplayOffset", offset);
        }

        @Override
        default Material getMinecartMaterial() {
            Material m = Material.matchMaterial(getType().getKey().getKey());
            return m != null && m.isItem() ? m : Material.MINECART;
        }
    }

    public interface KCommandMinecart extends CommandMinecart {
        @Override
        default String getCommand() {
            String c = VEntityKinds.string(this, "Command");
            return c == null ? "" : c;
        }

        @Override
        default void setCommand(String command) {
            merge(this, "Command", command == null ? "" : command);
        }
    }

    public interface KPoweredMinecart extends PoweredMinecart {
        @Override
        default int getFuel() {
            return integer(this, "Fuel", 0);
        }

        @Override
        default void setFuel(int fuel) {
            if (fuel < 0) {
                throw new IllegalArgumentException("Fuel must not be negative");
            }
            merge(this, "Fuel", (short) Math.min(Short.MAX_VALUE, fuel));
        }

        @Override
        default double getPushX() {
            return VEntityKinds.doubleOf(this, "PushX", 0);
        }

        @Override
        default double getPushZ() {
            return VEntityKinds.doubleOf(this, "PushZ", 0);
        }

        @Override
        default void setPushX(double x) {
            merge(this, "PushX", x);
        }

        @Override
        default void setPushZ(double z) {
            merge(this, "PushZ", z);
        }
    }

    public interface KHopperMinecart extends HopperMinecart {
        @Override
        default boolean isEnabled() {
            return VEntityKinds.bool(this, "Enabled", true);
        }

        @Override
        default void setEnabled(boolean enabled) {
            merge(this, "Enabled", b(enabled));
        }
    }

    public interface KExplosiveMinecart extends ExplosiveMinecart {
        @Override
        default int getFuseTicks() {
            return integer(this, "fuse", -1);
        }

        @Override
        default void setFuseTicks(int ticks) {
            merge(this, "fuse", ticks);
        }

        @Override
        default boolean isIgnited() {
            return getFuseTicks() > -1;
        }

        @Override
        default float getExplosionSpeedFactor() {
            return floatOf(this, "explosion_speed_factor", 0.75f);
        }

        @Override
        default void setExplosionSpeedFactor(float factor) {
            merge(this, "explosion_speed_factor", factor);
        }
    }
}
