// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.EnumSet;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.StructureBlock;
import org.bukkit.block.data.type.TechnicalPiston;
import org.bukkit.block.data.type.TestBlock;

/**
 * Block data methods that several interfaces declare with other types or meanings
 * ({@code Slab.getType} and {@code Chest.getType}, {@code MultipleFacing.getFaces} and
 * {@code Directional.getFaces}): one base class per meaning, chosen by the block's data class.
 */
final class BlockDataKinds {
    private BlockDataKinds() {}

    /** The base class for blocks of a data class: a kind below, or {@link VBlockData}. */
    static Class<? extends VBlockData> base(Class<?> data) {
        if (Chest.class.isAssignableFrom(data)) {
            return ChestKind.class;
        } else if (Slab.class.isAssignableFrom(data)) {
            return SlabKind.class;
        } else if (TechnicalPiston.class.isAssignableFrom(data)) {
            return PistonKind.class;
        } else if (Rail.class.isAssignableFrom(data)) {
            return RailKind.class;
        } else if (Stairs.class.isAssignableFrom(data)) {
            return StairsKind.class;
        } else if (Comparator.class.isAssignableFrom(data)) {
            return ComparatorKind.class;
        } else if (StructureBlock.class.isAssignableFrom(data)) {
            return StructureKind.class;
        } else if (TestBlock.class.isAssignableFrom(data)) {
            return TestBlockKind.class;
        } else if (MultipleFacing.class.isAssignableFrom(data)) {
            return MultipleFacingKind.class;
        }
        return VBlockData.class;
    }

    public abstract static class ChestKind extends VBlockData {
        protected ChestKind(int state) {
            super(state);
        }

        public Chest.Type getType() {
            return enumValue("type", Chest.Type.class);
        }

        public void setType(Chest.Type type) {
            enumValue("type", type);
        }
    }

    public abstract static class SlabKind extends VBlockData {
        protected SlabKind(int state) {
            super(state);
        }

        public Slab.Type getType() {
            return enumValue("type", Slab.Type.class);
        }

        public void setType(Slab.Type type) {
            enumValue("type", type);
        }
    }

    public abstract static class PistonKind extends VBlockData {
        protected PistonKind(int state) {
            super(state);
        }

        public TechnicalPiston.Type getType() {
            return enumValue("type", TechnicalPiston.Type.class);
        }

        public void setType(TechnicalPiston.Type type) {
            enumValue("type", type);
        }
    }

    public abstract static class RailKind extends VBlockData {
        protected RailKind(int state) {
            super(state);
        }

        public Rail.Shape getShape() {
            return enumValue("shape", Rail.Shape.class);
        }

        public void setShape(Rail.Shape shape) {
            if (!getShapes().contains(shape)) {
                throw new IllegalArgumentException(
                        "Invalid shape, only " + getShapes() + " are allowed for this block");
            }
            enumValue("shape", shape);
        }

        public Set<Rail.Shape> getShapes() {
            return enumValues("shape", Rail.Shape.class);
        }
    }

    public abstract static class StairsKind extends VBlockData {
        protected StairsKind(int state) {
            super(state);
        }

        public Stairs.Shape getShape() {
            return enumValue("shape", Stairs.Shape.class);
        }

        public void setShape(Stairs.Shape shape) {
            enumValue("shape", shape);
        }
    }

    public abstract static class ComparatorKind extends VBlockData {
        protected ComparatorKind(int state) {
            super(state);
        }

        public Comparator.Mode getMode() {
            return enumValue("mode", Comparator.Mode.class);
        }

        public void setMode(Comparator.Mode mode) {
            enumValue("mode", mode);
        }
    }

    public abstract static class StructureKind extends VBlockData {
        protected StructureKind(int state) {
            super(state);
        }

        public StructureBlock.Mode getMode() {
            return enumValue("mode", StructureBlock.Mode.class);
        }

        public void setMode(StructureBlock.Mode mode) {
            enumValue("mode", mode);
        }
    }

    public abstract static class TestBlockKind extends VBlockData {
        protected TestBlockKind(int state) {
            super(state);
        }

        public TestBlock.Mode getMode() {
            return enumValue("mode", TestBlock.Mode.class);
        }

        public void setMode(TestBlock.Mode mode) {
            enumValue("mode", mode);
        }
    }

    /** {@code MultipleFacing.getFaces}: the sides it has now (not the allowed facings of {@code Directional}). */
    public abstract static class MultipleFacingKind extends VBlockData {
        protected MultipleFacingKind(int state) {
            super(state);
        }

        @Override
        public Set<BlockFace> getFaces() {
            Set<BlockFace> out = EnumSet.noneOf(BlockFace.class);
            for (BlockFace f : getAllowedFaces()) {
                if (hasFace(f)) {
                    out.add(f);
                }
            }
            return out;
        }
    }
}
