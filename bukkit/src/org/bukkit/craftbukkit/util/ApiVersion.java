// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compatibility name of CraftBukkit's API versions (a plugin's {@code api-version}, compared part
 * by part): plugins read {@link #CURRENT} to learn the server's version (SkinsRestorer picks its
 * mappings by it).
 */
public final class ApiVersion implements Comparable<ApiVersion> {
    private static final Map<String, ApiVersion> VERSIONS = new ConcurrentHashMap<>();

    /** Plugins without {@code api-version}. */
    public static final ApiVersion NONE = new ApiVersion("none", new int[0]);

    public static final ApiVersion FLATTENING = getOrCreateVersion("1.13");
    public static final ApiVersion FIELD_NAME_PARITY = getOrCreateVersion("1.20.5");
    public static final ApiVersion ABSTRACT_COW = getOrCreateVersion("1.21.5");
    public static final ApiVersion CURRENT = getOrCreateVersion(org.openbukkit.VBuildInfo.minecraft());

    private final String version;
    private final int[] parts;

    private ApiVersion(String version, int[] parts) {
        this.version = version;
        this.parts = parts;
    }

    /** The version of a string like {@code 1.21.4} or {@code 26.4}; {@link #NONE} for {@code none} or null. */
    public static ApiVersion getOrCreateVersion(String version) {
        if (version == null || version.equals("none")) {
            return NONE;
        }
        return VERSIONS.computeIfAbsent(version, v -> {
            String[] split = v.split("\\.");
            int[] parts = new int[split.length];
            for (int i = 0; i < split.length; i++) {
                try {
                    parts[i] = Integer.parseInt(split[i]);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid version: " + v, e);
                }
            }
            return new ApiVersion(v, parts);
        });
    }

    public String getVersionString() {
        return version;
    }

    public boolean isNewerThan(ApiVersion other) {
        return compareTo(other) > 0;
    }

    public boolean isOlderThan(ApiVersion other) {
        return compareTo(other) < 0;
    }

    public boolean isNewerThanOrSameAs(ApiVersion other) {
        return compareTo(other) >= 0;
    }

    public boolean isOlderThanOrSameAs(ApiVersion other) {
        return compareTo(other) <= 0;
    }

    @Override
    public int compareTo(ApiVersion other) {
        if (this == NONE || other == NONE) {
            return this == other ? 0 : this == NONE ? -1 : 1;
        }
        for (int i = 0; i < Math.max(parts.length, other.parts.length); i++) {
            int a = i < parts.length ? parts[i] : 0;
            int b = i < other.parts.length ? other.parts[i] : 0;
            if (a != b) {
                return Integer.compare(a, b);
            }
        }
        return 0;
    }

    @Override
    public String toString() {
        return version;
    }
}
