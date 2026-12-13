// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.provider.type.spigot;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.PluginProvider;
import io.papermc.paper.plugin.provider.entrypoint.DependencyContext;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.plugin.java.JavaPlugin;
import org.openbukkit.PluginSource;

/** The plugin provider of a {@code plugin.yml} plugin, under Paper's name. */
public class SpigotPluginProvider implements PluginProvider<JavaPlugin> {
    private final PluginSource source;

    public SpigotPluginProvider(PluginSource source) {
        this.source = source;
    }

    @Override
    public Path getSource() {
        return source.path();
    }

    @Override
    public JarFile file() {
        return source.jar();
    }

    @Override
    public JavaPlugin createInstance() {
        try {
            return source.create();
        } catch (Exception e) {
            throw new IllegalStateException("Could not create " + source, e);
        }
    }

    @Override
    public PluginMeta getMeta() {
        return source.meta();
    }

    @Override
    public ComponentLogger getLogger() {
        return source.logger();
    }

    @Override
    public List<String> validateDependencies(DependencyContext context) {
        return source.missingDependencies(context);
    }

    /** Runs the plugin's {@code onLoad} once it is created ({@code processProvided}). */
    public void load(JavaPlugin plugin) {
        source.load(plugin);
    }

    @Override
    public String toString() {
        return "SpigotPluginProvider{" + source + "}";
    }
}
