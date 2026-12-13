// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.configuration;

/**
 * Present as on Paper, where it loads the server's configuration files: plugins look this class
 * up by name to tell Paper from Spigot (NpcPlugin disables itself without it; BetterHud,
 * BetterModel). The layer's configuration is Soulshale's.
 */
public final class PaperConfigurations {
    private PaperConfigurations() {}
}
