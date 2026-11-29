// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.help.HelpMap;
import org.bukkit.help.HelpTopic;
import org.bukkit.help.HelpTopicFactory;

/** The server's help topics: what plugins add, and the factories they register for their command classes. */
final class VHelpMap implements HelpMap {
    private final Map<String, HelpTopic> topics = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<Class<?>, HelpTopicFactory<?>> factories = new ConcurrentHashMap<>();
    private final List<String> ignored = new ArrayList<>();

    @Override
    public synchronized HelpTopic getHelpTopic(String topicName) {
        HelpTopic t = topics.get(topicName);
        if (t == null && topicName.startsWith("/") && topicName.length() > 1) {
            // CraftBukkit has a topic for every command (Skript sorts its index by "/skript").
            t = commandTopic(topicName.substring(1));
            if (t != null) {
                topics.put(topicName, t);
            }
        }
        return t;
    }

    /** The topic of a command of the command map, from its class's factory when one is registered. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private HelpTopic commandTopic(String label) {
        if (Layer.server == null || Layer.server.commandMap == null) {
            return null;
        }
        org.bukkit.command.Command command = Layer.server.commandMap.getCommand(label);
        if (command == null) {
            return null;
        }
        for (Class<?> c = command.getClass(); c != null; c = c.getSuperclass()) {
            HelpTopicFactory factory = factories.get(c);
            if (factory != null) {
                return factory.createTopic(command);
            }
        }
        return new org.bukkit.help.GenericCommandHelpTopic(command);
    }

    @Override
    public synchronized Collection<HelpTopic> getHelpTopics() {
        // A live view as on CraftBukkit: plugins remove topics through it (Skript replaces its index topic).
        return topics.values();
    }

    @Override
    public synchronized void addTopic(HelpTopic topic) {
        topics.putIfAbsent(topic.getName(), topic);
    }

    @Override
    public synchronized void clear() {
        topics.clear();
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
