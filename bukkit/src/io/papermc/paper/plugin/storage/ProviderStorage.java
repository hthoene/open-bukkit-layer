// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.storage;

import io.papermc.paper.plugin.entrypoint.dependency.MetaDependencyTree;
import io.papermc.paper.plugin.provider.PluginProvider;

/** The providers of one entry point, under Paper's name. */
public interface ProviderStorage<T> {
    void register(PluginProvider<T> provider);

    MetaDependencyTree createDependencyTree();

    void enter();

    Iterable<PluginProvider<T>> getRegisteredProviders();
}
