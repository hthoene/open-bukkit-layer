// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.destroystokyo.paper.SkinParts;
import java.util.ArrayList;
import java.util.List;

/**
 * The parts of a player skin that show, as Vanilla's bit mask (cape, jacket, left and right
 * sleeve, left and right pants leg, hat: bits 0 to 6).
 */
class VSkinParts implements SkinParts {
    static final int ALL = 0x7f;
    /** Vanilla's part names by bit (a mannequin's {@code hidden_layers}). */
    static final String[] NAMES = {
        "cape", "jacket", "left_sleeve", "right_sleeve", "left_pants_leg", "right_pants_leg", "hat"
    };

    int raw;

    VSkinParts(int raw) {
        this.raw = raw & ALL;
    }

    static Mutable mutable(int raw) {
        return new Changeable(raw);
    }

    /** The parts not hidden by a list of hidden part names. */
    static int fromHidden(List<?> hidden) {
        int raw = ALL;
        for (int i = 0; i < NAMES.length; i++) {
            if (hidden.contains(NAMES[i])) {
                raw &= ~(1 << i);
            }
        }
        return raw;
    }

    static List<String> hidden(int raw) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            if ((raw & 1 << i) == 0) {
                out.add(NAMES[i]);
            }
        }
        return out;
    }

    private boolean bit(int i) {
        return (raw & 1 << i) != 0;
    }

    @Override
    public boolean hasCapeEnabled() {
        return bit(0);
    }

    @Override
    public boolean hasJacketEnabled() {
        return bit(1);
    }

    @Override
    public boolean hasLeftSleeveEnabled() {
        return bit(2);
    }

    @Override
    public boolean hasRightSleeveEnabled() {
        return bit(3);
    }

    @Override
    public boolean hasLeftPantsEnabled() {
        return bit(4);
    }

    @Override
    public boolean hasRightPantsEnabled() {
        return bit(5);
    }

    @Override
    public boolean hasHatsEnabled() {
        return bit(6);
    }

    @Override
    public int getRaw() {
        return raw;
    }

    @Override
    public Mutable mutableCopy() {
        return new Changeable(raw);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SkinParts p && p.getRaw() == raw;
    }

    @Override
    public int hashCode() {
        return raw;
    }

    @Override
    public String toString() {
        return "SkinParts{raw=" + raw + "}";
    }

    /** Skin parts that can be changed. */
    static final class Changeable extends VSkinParts implements SkinParts.Mutable {
        Changeable(int raw) {
            super(raw);
        }

        private void set(int i, boolean on) {
            raw = on ? raw | 1 << i : raw & ~(1 << i);
        }

        @Override
        public void setCapeEnabled(boolean on) {
            set(0, on);
        }

        @Override
        public void setJacketEnabled(boolean on) {
            set(1, on);
        }

        @Override
        public void setLeftSleeveEnabled(boolean on) {
            set(2, on);
        }

        @Override
        public void setRightSleeveEnabled(boolean on) {
            set(3, on);
        }

        @Override
        public void setLeftPantsEnabled(boolean on) {
            set(4, on);
        }

        @Override
        public void setRightPantsEnabled(boolean on) {
            set(5, on);
        }

        @Override
        public void setHatsEnabled(boolean on) {
            set(6, on);
        }

        @Override
        public SkinParts immutableCopy() {
            return new VSkinParts(raw);
        }
    }
}
