// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import org.bukkit.help.HelpTopic;
import org.bukkit.help.HelpTopicFactory;

/** The server's help topics: what plugins add, and a topic for every command of the command map. */
final class VHelpMap extends org.bukkit.craftbukkit.help.SimpleHelpMap {
    /** The topic of a command of the command map, from its class's factory when one is registered. */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    protected HelpTopic commandTopic(String label) {
        if (Layer.server == null || Layer.server.commandMap == null) {
            return null;
        }
        org.bukkit.command.Command command = Layer.server.commandMap.getCommand(label);
        if (command == null) {
            return null;
        }
        HelpTopicFactory factory = factory(command.getClass());
        return factory != null ? factory.createTopic(command) : new org.bukkit.help.GenericCommandHelpTopic(command);
    }
}
