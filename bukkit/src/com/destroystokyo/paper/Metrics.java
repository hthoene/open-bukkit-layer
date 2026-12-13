// SPDX-License-Identifier: GPL-3.0-only
package com.destroystokyo.paper;

/**
 * Present as on Paper, where it sends the server's usage statistics: plugins (ProAntiTab) look
 * this class up by name to tell Paper from Spigot. Soulshale sends no such statistics.
 */
public final class Metrics {
    private Metrics() {}
}
