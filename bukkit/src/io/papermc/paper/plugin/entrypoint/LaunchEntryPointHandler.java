// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.entrypoint;

import io.papermc.paper.plugin.provider.PluginProvider;
import io.papermc.paper.plugin.storage.BootstrapProviderStorage;
import io.papermc.paper.plugin.storage.ProviderStorage;
import io.papermc.paper.plugin.storage.ServerPluginProviderStorage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The providers of the plugins found at start, per entry point, under Paper's name: the layer
 * registers one for every plugin jar it finds ({@link org.openbukkit.PluginSource}) and creates the
 * plugins itself. Plugins read the storages (Nova's add-on lookup), remove a plugin's providers
 * when they unload it (BetterStructures' hot swap) or load a jar through them at run time
 * (PlugManX: register, then enter with the storage's strategy).
 */
public class LaunchEntryPointHandler implements EntrypointHandler {
    public static final LaunchEntryPointHandler INSTANCE = new LaunchEntryPointHandler();

    private final Map<Entrypoint<?>, ProviderStorage<?>> storage = new LinkedHashMap<>();

    LaunchEntryPointHandler() {
        storage.put(Entrypoint.BOOTSTRAPPER, new BootstrapProviderStorage());
        storage.put(Entrypoint.PLUGIN, new ServerPluginProviderStorage());
    }

    @Override
    public void enter(Entrypoint<?> entrypoint) {
        ProviderStorage<?> s = storage.get(entrypoint);
        if (s == null) {
            throw new IllegalArgumentException("No storage registered for entrypoint " + entrypoint.getDebugName());
        }
        s.enter();
    }

    @Override
    public <T> void register(Entrypoint<T> entrypoint, PluginProvider<T> provider) {
        ProviderStorage<T> s = get(entrypoint);
        if (s == null) {
            throw new IllegalArgumentException("No storage registered for entrypoint " + entrypoint.getDebugName());
        }
        s.register(provider);
    }

    @SuppressWarnings("unchecked")
    public <T> ProviderStorage<T> get(Entrypoint<T> entrypoint) {
        return (ProviderStorage<T>) storage.get(entrypoint);
    }

    public Map<Entrypoint<?>, ProviderStorage<?>> getStorage() {
        return storage;
    }
}
