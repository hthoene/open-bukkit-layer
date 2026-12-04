// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.AbstractConfiguration;
import org.apache.logging.log4j.core.config.ConfigurationSource;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;

/**
 * The console as on Paper: Log4j Core is the logging back end, with one logger context for the
 * layer and all plugins, and everything the layer and the plugins log (also through
 * {@code java.util.logging} and SLF4J) passes its root logger. Plugins that add filters or
 * appenders to it ({@code (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()}:
 * AuthMe hides passwords, DiscordSRV mirrors the console) work; the one appender writes to the
 * server log.
 */
final class Log4j {
    private Log4j() {}

    /** Configures Log4j before its first use. */
    static void install() {
        System.setProperty("log4j2.contextSelector", "org.apache.logging.log4j.core.selector.BasicContextSelector");
        System.setProperty("log4j2.shutdownHookEnabled", "false");
        System.setProperty("log4j2.disable.jmx", "true");
        System.setProperty("log4j2.statusLoggerLevel", "ERROR");
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        context.setConfiguration(new Config());
    }

    /** One appender on the root logger, level INFO. */
    private static final class Config extends AbstractConfiguration {
        Config() {
            super(null, ConfigurationSource.NULL_SOURCE);
            setName("Soulshale");
        }

        @Override
        protected void doConfigure() {
            ServerLog appender = new ServerLog();
            appender.start();
            addAppender(appender);
            LoggerConfig root = getRootLogger();
            root.getAppenders().keySet().forEach(root::removeAppender);
            root.addAppender(appender, null, null);
            root.setLevel(Level.INFO);
        }
    }

    /** Writes log events to the server log. */
    private static final class ServerLog extends AbstractAppender {
        ServerLog() {
            super("Soulshale", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            Level level = event.getLevel();
            int out = level.isMoreSpecificThan(Level.ERROR) ? SsCore.log_level.ERROR
                    : level.isMoreSpecificThan(Level.WARN) ? SsCore.log_level.WARN : SsCore.log_level.INFO;
            String text = event.getMessage() == null ? "" : event.getMessage().getFormattedMessage();
            if (event.getThrown() != null) {
                text += "\n" + Native.trace(event.getThrown());
            }
            Native.log(out, text);
        }
    }

    /** Logs a JUL record through Log4j (its root logger's filters and the appender). */
    static void log(String logger, java.util.logging.Level julLevel, String message, Throwable thrown) {
        int v = julLevel.intValue();
        Level level = v >= java.util.logging.Level.SEVERE.intValue() ? Level.ERROR
                : v >= java.util.logging.Level.WARNING.intValue() ? Level.WARN
                : v >= java.util.logging.Level.INFO.intValue() ? Level.INFO
                : v >= java.util.logging.Level.FINE.intValue() ? Level.DEBUG : Level.TRACE;
        LogManager.getLogger(logger == null ? "" : logger).log(level, message, thrown);
    }
}
