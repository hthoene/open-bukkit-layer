// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.provider;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.entrypoint.DependencyContext;
import java.nio.file.Path;
import java.util.jar.JarFile;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

/** What a plugin jar provides to an entry point (a bootstrapper or a plugin), under Paper's name. */
public interface PluginProvider<T> {
    Path getSource();

    default Path getFileName() {
        return getSource().getFileName();
    }

    default Path getParentSource() {
        return getSource().getParent();
    }

    JarFile file();

    T createInstance();

    PluginMeta getMeta();

    ComponentLogger getLogger();

    /** The required dependencies {@code context} does not have. */
    java.util.List<String> validateDependencies(DependencyContext context);
}
