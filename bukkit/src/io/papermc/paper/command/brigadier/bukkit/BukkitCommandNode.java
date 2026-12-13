// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.command.brigadier.bukkit;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Arrays;
import org.bukkit.command.Command;

/**
 * A Bukkit command as a Brigadier literal, under Paper's name. Command libraries (CommandAPI) tell
 * Bukkit's commands in a dispatcher by their {@link BukkitBrigCommand}.
 */
public class BukkitCommandNode extends LiteralCommandNode<CommandSourceStack> {
    private final Command command;

    private BukkitCommandNode(String literal, Command command, BukkitBrigCommand run) {
        super(literal, run, source -> command.testPermissionSilent(source.getSender()), null, null, false);
        this.command = command;
    }

    /** The node of {@code command} under {@code name}. */
    public static BukkitCommandNode of(String name, Command command) {
        return new BukkitCommandNode(name, command, new BukkitBrigCommand(command, name));
    }

    public Command getBukkitCommand() {
        return command;
    }

    /** Runs the Bukkit command with the words after the label. */
    public static class BukkitBrigCommand implements com.mojang.brigadier.Command<CommandSourceStack> {
        private final Command command;
        private final String literal;

        BukkitBrigCommand(Command command, String literal) {
            this.command = command;
            this.literal = literal;
        }

        @Override
        public int run(CommandContext<CommandSourceStack> context) {
            String[] words = context.getInput().split(" ", -1);
            String[] args = Arrays.copyOfRange(words, 1, words.length);
            return command.execute(context.getSource().getSender(), literal, args) ? 1 : 0;
        }
    }
}
