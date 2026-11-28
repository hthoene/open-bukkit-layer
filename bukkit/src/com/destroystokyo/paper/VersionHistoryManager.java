// SPDX-License-Identifier: GPL-3.0-only
package com.destroystokyo.paper;

/**
 * Present as on Paper, where it records the server versions a world ran on: plugins (MythicMobs
 * and others) look this class up by name to tell Paper from Spigot. The layer keeps no history.
 */
public final class VersionHistoryManager {
    private VersionHistoryManager() {}

    /** One recorded version; none are recorded. */
    public static final class VersionData {
        private VersionData() {}

        public String getCurrentVersion() {
            return org.bukkit.Bukkit.getVersion();
        }

        public String getOldVersion() {
            return null;
        }
    }
}
