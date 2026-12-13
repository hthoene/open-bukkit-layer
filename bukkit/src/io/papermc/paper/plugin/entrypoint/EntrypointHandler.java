// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.entrypoint;

import io.papermc.paper.plugin.provider.PluginProvider;

/** Takes plugin providers per entry point and loads them when the entry point is entered (Paper's name). */
public interface EntrypointHandler {
    <T> void register(Entrypoint<T> entrypoint, PluginProvider<T> provider);

    void enter(Entrypoint<?> entrypoint);
}
