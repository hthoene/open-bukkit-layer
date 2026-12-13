// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.provider.type.paper;

import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.PluginProvider;
import io.papermc.paper.plugin.provider.entrypoint.DependencyContext;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.plugin.java.JavaPlugin;
import org.openbukkit.PluginSource;

/**
 * A Paper plugin jar ({@code paper-plugin.yml}) and its two providers, under Paper's names: the
 * bootstrap provider (only with a {@code bootstrapper}) and the plugin provider. The layer runs a
 * plugin's bootstrapper when it creates the plugin, in the plugin provider's
 * {@link PaperServerPluginProvider#createInstance()}; the bootstrap provider gives no instance of
 * its own.
 */
public class PaperPluginParent {
    private final PluginSource source;

    public PaperPluginParent(PluginSource source) {
        this.source = source;
    }

    public boolean shouldCreateBootstrap() {
        return source.bootstrapper();
    }

    public PaperBootstrapProvider createBootstrapProvider() {
        return new PaperBootstrapProvider();
    }

    public PaperServerPluginProvider createPluginProvider(PaperBootstrapProvider bootstrapProvider) {
        return new PaperServerPluginProvider(bootstrapProvider);
    }

    @Override
    public String toString() {
        return "PaperPluginParent{" + source + "}";
    }

    /** The provider of a Paper plugin's bootstrapper. */
    public class PaperBootstrapProvider implements PluginProvider<PluginBootstrap> {
        public PaperBootstrapProvider() {}

        @Override
        public Path getSource() {
            return source.path();
        }

        @Override
        public JarFile file() {
            return source.jar();
        }

        /** Null: the bootstrapper runs when the plugin provider creates the plugin. */
        @Override
        public PluginBootstrap createInstance() {
            return null;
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

        @Override
        public String toString() {
            return "PaperBootstrapProvider{" + source + "}";
        }
    }

    /** The provider of a Paper plugin's {@link JavaPlugin}. */
    public class PaperServerPluginProvider implements PluginProvider<JavaPlugin> {
        private final PaperBootstrapProvider bootstrapProvider;

        PaperServerPluginProvider(PaperBootstrapProvider bootstrapProvider) {
            this.bootstrapProvider = bootstrapProvider;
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
            return "PaperServerPluginProvider{" + source + ", bootstrap=" + (bootstrapProvider != null) + "}";
        }
    }
}
