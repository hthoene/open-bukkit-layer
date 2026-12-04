// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.help;

import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.help.HelpTopic;

/** A help topic with fixed texts, shown to whoever has its permission (all when it has none). */
public class CustomHelpTopic extends HelpTopic {
    private final String permissionNode;

    public CustomHelpTopic(String name, String shortText, String fullText, String permissionNode) {
        this.name = name;
        this.shortText = shortText;
        this.fullText = shortText + "\n" + fullText;
        this.permissionNode = permissionNode;
    }

    @Override
    public boolean canSee(CommandSender sender) {
        if (sender instanceof ConsoleCommandSender || permissionNode == null || permissionNode.isEmpty()) {
            return true;
        }
        return sender.hasPermission(permissionNode);
    }
}
