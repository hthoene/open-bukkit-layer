// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.help;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.help.HelpMap;
import org.bukkit.help.HelpTopic;
import org.bukkit.help.HelpTopicFactory;

/**
 * Compatibility name of the server's help map: plugins (the CommandAPI) add their command topics
 * straight into {@code helpTopics}. The layer's subclass adds a topic for every command.
 */
public class SimpleHelpMap implements HelpMap {
    private final Map<String, HelpTopic> helpTopics = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<Class<?>, HelpTopicFactory<?>> factories = new ConcurrentHashMap<>();
    private final List<String> ignored = new ArrayList<>();

    protected SimpleHelpMap() {}

    @Override
    public synchronized HelpTopic getHelpTopic(String topicName) {
        HelpTopic t = helpTopics.get(topicName);
        if (t == null && topicName.startsWith("/") && topicName.length() > 1) {
            // CraftBukkit has a topic for every command (Skript sorts its index by "/skript").
            t = commandTopic(topicName.substring(1));
            if (t != null) {
                helpTopics.put(topicName, t);
            }
        }
        return t;
    }

    /** The topic of a command, null when there is no such command. */
    protected HelpTopic commandTopic(String label) {
        return null;
    }

    /** The factory registered for a command class or one of its superclasses, null without one. */
    protected HelpTopicFactory<?> factory(Class<?> commandClass) {
        for (Class<?> c = commandClass; c != null; c = c.getSuperclass()) {
            HelpTopicFactory<?> f = factories.get(c);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    @Override
    public synchronized Collection<HelpTopic> getHelpTopics() {
        // A live view as on CraftBukkit: plugins remove topics through it (Skript replaces its index topic).
        return helpTopics.values();
    }

    @Override
    public synchronized void addTopic(HelpTopic topic) {
        helpTopics.putIfAbsent(topic.getName(), topic);
    }

    @Override
    public synchronized void clear() {
        helpTopics.clear();
    }

    @Override
    public void registerHelpTopicFactory(Class<?> commandClass, HelpTopicFactory<?> factory) {
        factories.put(commandClass, factory);
    }

    @Override
    public List<String> getIgnoredPlugins() {
        return ignored;
    }
}
