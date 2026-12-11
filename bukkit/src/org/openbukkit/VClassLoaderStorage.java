// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.plugin.provider.classloader.ClassLoaderAccess;
import io.papermc.paper.plugin.provider.classloader.ConfiguredPluginClassLoader;
import io.papermc.paper.plugin.provider.classloader.PaperClassLoaderStorage;
import io.papermc.paper.plugin.provider.classloader.PluginClassLoaderGroup;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bukkit.plugin.java.PluginClassLoader;

/**
 * Paper's {@link PaperClassLoaderStorage}: one global group over every plugin's loader (in load
 * order, then the loaders plugins register themselves), which every plugin can see, as the
 * layer's plugin loaders see each other's classes ({@link VPluginClassLoader}).
 */
public final class VClassLoaderStorage implements PaperClassLoaderStorage {
    private static final Group GLOBAL = new Group();

    /** The group every plugin's classes are found in. */
    static PluginClassLoaderGroup global() {
        return GLOBAL;
    }

    /** Paper's global group, which plugins reach by reflection. */
    public PluginClassLoaderGroup getGlobalGroup() {
        return GLOBAL;
    }

    @Override
    public PluginClassLoaderGroup registerSpigotGroup(PluginClassLoader loader) {
        return GLOBAL;
    }

    @Override
    public PluginClassLoaderGroup registerOpenGroup(ConfiguredPluginClassLoader loader) {
        GLOBAL.add(loader);
        return GLOBAL;
    }

    @Override
    public PluginClassLoaderGroup registerAccessBackedGroup(
            ConfiguredPluginClassLoader loader, ClassLoaderAccess access) {
        GLOBAL.add(loader);
        return GLOBAL;
    }

    @Override
    public void unregisterClassloader(ConfiguredPluginClassLoader loader) {
        GLOBAL.remove(loader);
    }

    @Override
    public boolean registerUnsafePlugin(ConfiguredPluginClassLoader loader) {
        GLOBAL.add(loader);
        return true;
    }

    /** The plugins' loaders and the ones registered on top of them. */
    static final class Group implements PluginClassLoaderGroup {
        private final List<ConfiguredPluginClassLoader> extra = new CopyOnWriteArrayList<>();

        @Override
        public Class<?> getClassByName(String name, boolean resolve, ConfiguredPluginClassLoader requester) {
            for (VPluginClassLoader l : VPluginClassLoader.ALL) {
                Class<?> c = find(l, name, resolve, requester);
                if (c != null) {
                    return c;
                }
            }
            for (ConfiguredPluginClassLoader l : extra) {
                Class<?> c = find(l, name, resolve, requester);
                if (c != null) {
                    return c;
                }
            }
            return null;
        }

        private static Class<?> find(
                ConfiguredPluginClassLoader l, String name, boolean resolve, ConfiguredPluginClassLoader requester) {
            if (l == requester) {
                return null;
            }
            try {
                return l.loadClass(name, resolve, false, true);
            } catch (ClassNotFoundException e) {
                return null;
            }
        }

        @Override
        public void remove(ConfiguredPluginClassLoader loader) {
            extra.remove(loader);
        }

        @Override
        public void add(ConfiguredPluginClassLoader loader) {
            if (!(loader instanceof VPluginClassLoader) && !extra.contains(loader)) {
                extra.add(loader);
            }
        }

        @Override
        public ClassLoaderAccess getAccess() {
            return loader -> true;
        }
    }
}
