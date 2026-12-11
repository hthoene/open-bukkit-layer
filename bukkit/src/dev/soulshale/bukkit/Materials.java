// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import java.util.Arrays;
import java.util.Locale;
import org.bukkit.Material;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/** Block state ids ↔ {@link Material}, cached in arrays indexed by state id and by ordinal. */
public final class Materials {
    private Materials() {}

    private static Material[] byState = new Material[0];
    private static final int[] STATE = new int[Material.values().length];

    static {
        Arrays.fill(STATE, -1);
    }

    /** The materials before the first legacy one (Bukkit declares the legacy ones last). */
    private static final Material[] MODERN = modern();

    private static Material[] modern() {
        Material[] all = Material.values();
        int n = 0;
        while (n < all.length && !all[n].isLegacy()) {
            n++;
        }
        return Arrays.copyOf(all, n);
    }

    /** {@code Material.values()} for plugins, as on Paper: without the legacy materials. */
    public static Material[] modernValues() {
        return MODERN.clone();
    }

    /** The material of a block state id. */
    public static Material of(int state) {
        Material[] table = byState;
        if (state >= 0 && state < table.length && table[state] != null) {
            return table[state];
        }
        return slow(state);
    }

    private static synchronized Material slow(int state) {
        Native.scratch();
        String name = Native.readString(buf -> SoulBlocks.state_text(Native.plugin, state, buf));
        if (name == null) {
            return Material.AIR;
        }
        int props = name.indexOf('[');
        String key = (props < 0 ? name : name.substring(0, props)).replace("minecraft:", "");
        Material m = Material.getMaterial(key.toUpperCase(Locale.ROOT));
        if (m == null) {
            m = Material.AIR;
        }
        if (state >= byState.length) {
            byState = Arrays.copyOf(byState, Math.max(state + 1, byState.length * 2));
        }
        byState[state] = m;
        return m;
    }

    /** The default block state id of a block material. */
    public static int state(Material m) {
        int id = STATE[m.ordinal()];
        if (id >= 0) {
            return id;
        }
        // A legacy material (a plugin without api-version): today's block.
        Material block = m.isLegacy() ? LegacyMaterials.modern(m, 0, false) : m;
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(SoulBlocks.parse_state(Native.plugin, s.str(block.getKey().toString()), out), "block state of " + m);
        id = out.get(JAVA_INT, 0);
        STATE[m.ordinal()] = id;
        return id;
    }

    /** The Bukkit instrument of a note block {@code instrument} value ({@code harp}, {@code basedrum}...). */
    public static org.bukkit.Instrument instrument(String value) {
        return BlockSystemEvents.instrument(value);
    }
}
