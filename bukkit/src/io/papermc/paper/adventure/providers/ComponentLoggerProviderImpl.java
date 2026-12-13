// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.adventure.providers;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import net.kyori.adventure.text.logger.slf4j.ComponentLoggerProvider;
import org.openbukkit.Texts;

/**
 * Paper's provider of Adventure's component loggers, under Paper's name: plugins (EssentialsX) look
 * it up by name to log through {@code Plugin.getComponentLogger()}. Its loggers are the layer's
 * console loggers.
 */
public class ComponentLoggerProviderImpl implements ComponentLoggerProvider {
    private final ComponentLoggerProvider console = new Texts.ConsoleLoggers();

    @Override
    public ComponentLogger logger(LoggerHelper helper, String name) {
        return console.logger(helper, name);
    }
}
