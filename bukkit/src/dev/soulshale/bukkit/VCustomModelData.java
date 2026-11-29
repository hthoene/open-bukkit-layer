// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Color;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

/** The {@code minecraft:custom_model_data} component of an item: lists of floats, flags, strings and colors. */
final class VCustomModelData implements CustomModelDataComponent {
    private List<Float> floats = new ArrayList<>();
    private List<Boolean> flags = new ArrayList<>();
    private List<String> strings = new ArrayList<>();
    private List<Color> colors = new ArrayList<>();

    /** Reads the component (parsed SNBT). */
    void read(Map<?, ?> m) {
        if (m.get("floats") instanceof List<?> l) {
            l.forEach(x -> {
                if (x instanceof Number n) {
                    floats.add(n.floatValue());
                }
            });
        }
        if (m.get("flags") instanceof List<?> l) {
            l.forEach(x -> flags.add(Boolean.TRUE.equals(x) || (x instanceof Number n && n.intValue() != 0)));
        }
        if (m.get("strings") instanceof List<?> l) {
            l.forEach(x -> strings.add(String.valueOf(x)));
        }
        if (m.get("colors") instanceof List<?> l) {
            l.forEach(x -> {
                if (x instanceof Number n) {
                    colors.add(Color.fromRGB(n.intValue() & 0xFFFFFF));
                }
            });
        }
    }

    /** The component as parsed SNBT (empty lists left out). */
    static Map<String, Object> write(CustomModelDataComponent c) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (!c.getFloats().isEmpty()) {
            m.put("floats", new ArrayList<Object>(c.getFloats()));
        }
        if (!c.getFlags().isEmpty()) {
            m.put("flags", new ArrayList<Object>(c.getFlags()));
        }
        if (!c.getStrings().isEmpty()) {
            m.put("strings", new ArrayList<Object>(c.getStrings()));
        }
        if (!c.getColors().isEmpty()) {
            List<Object> rgb = new ArrayList<>();
            c.getColors().forEach(x -> rgb.add(x.asRGB()));
            m.put("colors", rgb);
        }
        return m;
    }

    @Override
    public List<Float> getFloats() {
        return List.copyOf(floats);
    }

    @Override
    public void setFloats(List<Float> floats) {
        this.floats = new ArrayList<>(floats);
    }

    @Override
    public List<Boolean> getFlags() {
        return List.copyOf(flags);
    }

    @Override
    public void setFlags(List<Boolean> flags) {
        this.flags = new ArrayList<>(flags);
    }

    @Override
    public List<String> getStrings() {
        return List.copyOf(strings);
    }

    @Override
    public void setStrings(List<String> strings) {
        this.strings = new ArrayList<>(strings);
    }

    @Override
    public List<Color> getColors() {
        return List.copyOf(colors);
    }

    @Override
    public void setColors(List<Color> colors) {
        this.colors = new ArrayList<>(colors);
    }

    @Override
    public Map<String, Object> serialize() {
        return write(this);
    }
}
