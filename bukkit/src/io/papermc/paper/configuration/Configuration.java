// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.configuration;

/**
 * Present as on Paper, where it is the base of the server's configuration: plugins (Towny and
 * others) look this class up by name to tell Paper from Spigot. The layer's configuration is
 * Vanillite's.
 */
public final class Configuration {
    private Configuration() {}
}
