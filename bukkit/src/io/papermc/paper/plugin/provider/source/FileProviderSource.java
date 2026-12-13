// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.provider.source;

import io.papermc.paper.plugin.entrypoint.EntrypointHandler;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import org.openbukkit.PluginSource;

/**
 * Makes the providers of one plugin jar, under Paper's name: PlugManX loads a jar at run time by
 * registering its providers into the launch storages through this ({@code prepareContext}, then
 * {@code registerProviders}). A Paper plugin gives a bootstrap provider (with a bootstrapper) and a
 * plugin provider, a {@code plugin.yml} plugin a Spigot plugin provider.
 */
public class FileProviderSource {
    /** The description of a jar in error messages ({@code "File '<path>'"}). */
    private final Function<Path, String> contextChecker;

    public FileProviderSource(Function<Path, String> contextChecker) {
        this.contextChecker = contextChecker;
    }

    /** The jar to read: it must be a file. */
    public Path prepareContext(Path context) {
        if (!Files.isRegularFile(context)) {
            throw new IllegalArgumentException(contextChecker.apply(context) + " is not a file");
        }
        return context;
    }

    public void registerProviders(EntrypointHandler entrypointHandler, Path context) throws Exception {
        PluginSource source = PluginSource.of(context);
        if (source == null) {
            throw new IllegalArgumentException(
                    contextChecker.apply(context) + " has no plugin.yml or paper-plugin.yml");
        }
        PluginSource.register(entrypointHandler, source);
    }
}
