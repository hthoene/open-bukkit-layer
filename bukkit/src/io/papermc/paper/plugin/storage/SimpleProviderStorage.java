// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.storage;

import io.papermc.paper.plugin.entrypoint.dependency.MetaDependencyTree;
import io.papermc.paper.plugin.entrypoint.strategy.ProviderLoadingStrategy;
import io.papermc.paper.plugin.provider.PluginProvider;
import java.util.ArrayList;
import java.util.List;

/**
 * Providers in registration order and the strategy that loads them, under Paper's names
 * ({@code providers}, {@code strategy}: plugin managers read and edit them by reflection). Entering
 * loads the providers whose plugin is not loaded yet, in dependency order, and hands each
 * instance to {@link #processProvided}.
 */
public abstract class SimpleProviderStorage<T> implements ProviderStorage<T> {
    protected final List<PluginProvider<T>> providers = new ArrayList<>();
    protected ProviderLoadingStrategy<T> strategy;

    protected SimpleProviderStorage(ProviderLoadingStrategy<T> strategy) {
        this.strategy = strategy;
    }

    @Override
    public void register(PluginProvider<T> provider) {
        providers.add(provider);
    }

    @Override
    public void enter() {
        List<PluginProvider<T>> loading = new ArrayList<>(providers);
        filterLoadingProviders(loading);
        for (ProviderLoadingStrategy.ProviderPair<T> pair : strategy.loadProviders(loading, createDependencyTree())) {
            processProvided(pair.provider(), pair.provided());
        }
    }

    @Override
    public MetaDependencyTree createDependencyTree() {
        return new MetaDependencyTree();
    }

    @Override
    public Iterable<PluginProvider<T>> getRegisteredProviders() {
        return providers;
    }

    public void processProvided(PluginProvider<T> provider, T provided) {}

    protected void filterLoadingProviders(List<PluginProvider<T>> providers) {}

    @Override
    public String toString() {
        return getClass().getSimpleName() + "{providers=" + providers + ", strategy=" + strategy + "}";
    }
}
