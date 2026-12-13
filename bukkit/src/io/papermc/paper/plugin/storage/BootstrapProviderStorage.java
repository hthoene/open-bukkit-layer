// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.storage;

import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.entrypoint.strategy.modern.ModernPluginLoadingStrategy;

/**
 * The bootstrapper providers ({@code Entrypoint.BOOTSTRAPPER}), under Paper's name. The layer runs
 * a bootstrapper when it creates its plugin, so entering this storage loads nothing itself.
 */
public class BootstrapProviderStorage extends SimpleProviderStorage<PluginBootstrap> {
    public BootstrapProviderStorage() {
        super(new ModernPluginLoadingStrategy<>());
    }
}
