// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Banner;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;

/**
 * The banner of a shield item ({@code BlockStateMeta.getBlockState()} of a shield is a
 * {@link Banner}): its base colour and patterns, read from and written to the shield's
 * {@code minecraft:base_color} and {@code minecraft:banner_patterns} components. Not placed
 * anywhere; what a placed block would answer throws.
 */
public abstract class VBannerState implements Banner {
    static final String BASE_COLOR = "minecraft:base_color";
    static final String PATTERNS = "minecraft:banner_patterns";

    private DyeColor base;
    private final List<Pattern> patterns = new ArrayList<>();

    protected VBannerState() {}

    /** The banner of a shield's components. */
    static VBannerState of(Map<String, Object> components) {
        VBannerState b = Impl.create(VBannerState.class);
        if (components.get(BASE_COLOR) instanceof String c) {
            b.base = dye(c);
        }
        if (components.get(PATTERNS) instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m
                        && m.get("pattern") instanceof String p
                        && m.get("color") instanceof String c) {
                    PatternType type = Registry.BANNER_PATTERN.get(NamespacedKey.fromString(p));
                    DyeColor color = dye(c);
                    if (type != null && color != null) {
                        b.patterns.add(new Pattern(color, type));
                    }
                }
            }
        }
        return b;
    }

    /** Writes this banner into a shield's components. */
    void writeTo(Map<String, Object> components) {
        if (base == null) {
            components.remove(BASE_COLOR);
        } else {
            components.put(BASE_COLOR, base.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (patterns.isEmpty()) {
            components.remove(PATTERNS);
        } else {
            List<Object> list = new ArrayList<>();
            for (Pattern p : patterns) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("pattern", p.getPattern().getKey().toString());
                m.put("color", p.getColor().name().toLowerCase(java.util.Locale.ROOT));
                list.add(m);
            }
            components.put(PATTERNS, list);
        }
    }

    /** The patterns of a {@code minecraft:banner_patterns} list (unknown ones left out). */
    static List<Pattern> patterns(Object list) {
        List<Pattern> out = new ArrayList<>();
        if (list instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m
                        && m.get("pattern") instanceof String p
                        && m.get("color") instanceof String c) {
                    PatternType type = Registry.BANNER_PATTERN.get(NamespacedKey.fromString(p));
                    DyeColor color = dye(c);
                    if (type != null && color != null) {
                        out.add(new Pattern(color, type));
                    }
                }
            }
        }
        return out;
    }

    /** Patterns as a {@code minecraft:banner_patterns} list. */
    static List<Object> patternsNbt(List<Pattern> patterns) {
        List<Object> list = new ArrayList<>();
        for (Pattern p : patterns) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("pattern", p.getPattern().getKey().toString());
            m.put("color", p.getColor().name().toLowerCase(java.util.Locale.ROOT));
            list.add(m);
        }
        return list;
    }

    static DyeColor dye(String name) {
        try {
            return DyeColor.valueOf(name.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public Material getType() {
        return base == null ? Material.WHITE_BANNER : Material.valueOf(base.name() + "_BANNER");
    }

    @Override
    public DyeColor getBaseColor() {
        return base == null ? DyeColor.WHITE : base;
    }

    @Override
    public void setBaseColor(DyeColor color) {
        base = color;
    }

    @Override
    public List<Pattern> getPatterns() {
        return new ArrayList<>(patterns);
    }

    @Override
    public void setPatterns(List<Pattern> patterns) {
        this.patterns.clear();
        this.patterns.addAll(patterns);
    }

    @Override
    public void addPattern(Pattern pattern) {
        patterns.add(pattern);
    }

    @Override
    public Pattern getPattern(int i) {
        return patterns.get(i);
    }

    @Override
    public Pattern removePattern(int i) {
        return patterns.remove(i);
    }

    @Override
    public void setPattern(int i, Pattern pattern) {
        patterns.set(i, pattern);
    }

    @Override
    public int numberOfPatterns() {
        return patterns.size();
    }

    @Override
    public boolean isPlaced() {
        return false;
    }
}
