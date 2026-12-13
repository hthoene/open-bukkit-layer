// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.entrypoint.dependency;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.PluginProvider;
import io.papermc.paper.plugin.provider.entrypoint.DependencyContext;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The plugins (and the names they provide) known to a loading step and what each depends on, under
 * Paper's name: a plugin's required dependencies must be in the tree before it loads.
 */
public class MetaDependencyTree implements DependencyContext {
    /** Names and provided names of the plugins in the tree, with how many plugins give each. */
    private final Map<String, Integer> dependencies = new HashMap<>();
    /** Per plugin name: the plugins it depends on (required, soft and before it). */
    private final Map<String, List<String>> edges = new HashMap<>();

    public synchronized void add(PluginMeta meta) {
        for (String id : ids(meta)) {
            dependencies.merge(id, 1, Integer::sum);
        }
        List<String> to = new ArrayList<>(meta.getPluginDependencies());
        to.addAll(meta.getPluginSoftDependencies());
        edges.put(meta.getName(), to);
    }

    public synchronized void remove(PluginMeta meta) {
        for (String id : ids(meta)) {
            dependencies.computeIfPresent(id, (k, n) -> n > 1 ? n - 1 : null);
        }
        edges.remove(meta.getName());
    }

    public void add(PluginProvider<?> provider) {
        add(provider.getMeta());
    }

    public void remove(PluginProvider<?> provider) {
        remove(provider.getMeta());
    }

    public synchronized void addDirectDependency(String dependency) {
        dependencies.merge(dependency, 1, Integer::sum);
    }

    @Override
    public synchronized boolean hasDependency(String pluginIdentifier) {
        return dependencies.containsKey(pluginIdentifier);
    }

    @Override
    public synchronized boolean isTransitiveDependency(PluginMeta plugin, PluginMeta depend) {
        Set<String> target = new HashSet<>(ids(depend));
        Set<String> seen = new HashSet<>();
        ArrayDeque<String> todo = new ArrayDeque<>(List.of(plugin.getName()));
        while (!todo.isEmpty()) {
            for (String next : edges.getOrDefault(todo.poll(), List.of())) {
                if (target.contains(next)) {
                    return true;
                }
                if (seen.add(next)) {
                    todo.add(next);
                }
            }
        }
        return false;
    }

    private static List<String> ids(PluginMeta meta) {
        List<String> ids = new ArrayList<>(meta.getProvidedPlugins());
        ids.add(meta.getName());
        return ids;
    }

    @Override
    public synchronized String toString() {
        return "MetaDependencyTree{" + dependencies.keySet() + "}";
    }
}
