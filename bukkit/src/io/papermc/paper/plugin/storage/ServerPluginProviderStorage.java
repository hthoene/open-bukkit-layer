// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.storage;

import io.papermc.paper.plugin.entrypoint.strategy.modern.ModernPluginLoadingStrategy;
import io.papermc.paper.plugin.provider.PluginProvider;
import io.papermc.paper.plugin.provider.type.paper.PaperPluginParent;
import io.papermc.paper.plugin.provider.type.spigot.SpigotPluginProvider;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The plugin providers ({@code Entrypoint.PLUGIN}), under Paper's name. A provider whose plugin is
 * loaded already is left out when the storage is entered; a plugin created here is registered (the
 * layer's {@code PluginSource.create}) and its {@code onLoad} runs in {@link #processProvided}.
 */
public class ServerPluginProviderStorage extends SimpleProviderStorage<JavaPlugin> {
    public ServerPluginProviderStorage() {
        super(new ModernPluginLoadingStrategy<>());
    }

    @Override
    protected void filterLoadingProviders(List<PluginProvider<JavaPlugin>> providers) {
        providers.removeIf(p -> Bukkit.getServer() != null
                && Bukkit.getPluginManager().getPlugin(p.getMeta().getName()) != null);
    }

    @Override
    public void processProvided(PluginProvider<JavaPlugin> provider, JavaPlugin provided) {
        if (provider instanceof PaperPluginParent.PaperServerPluginProvider paper) {
            paper.load(provided);
        } else if (provider instanceof SpigotPluginProvider spigot) {
            spigot.load(provided);
        }
    }
}
