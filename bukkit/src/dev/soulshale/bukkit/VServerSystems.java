// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.command.FormattedCommandAlias;
import org.bukkit.entity.Entity;

/** Server methods of the game systems around commands. */
public abstract class VServerSystems extends VServerExtra {
    /** Vanilla's entity selector ({@code @e[type=cow,distance=..5]}, a name or a UUID) as {@code sender} runs it. */
    @Override
    public List<Entity> selectEntities(CommandSender sender, String selector) {
        if (sender == null || selector == null) {
            throw new IllegalArgumentException("sender and selector cannot be null");
        }
        StringReader reader = new StringReader(selector);
        try {
            var resolver = ArgumentTypes.entities().parse(reader);
            if (reader.canRead()) {
                throw new IllegalArgumentException("Could not parse selector: " + selector + " (trailing data)");
            }
            return new ArrayList<>(resolver.resolve(PaperCommands.Source.of(sender)));
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException("Could not parse selector: " + selector, e);
        }
    }

    /** A sender with the console's permissions whose feedback goes to {@code feedback}. */
    @Override
    public CommandSender createCommandSender(Consumer<? super Component> feedback) {
        if (feedback == null) {
            throw new IllegalArgumentException("feedback cannot be null");
        }
        return VSenders.feedback(feedback);
    }

    /** Reads {@code commands.yml}'s aliases again: the old alias commands go, the new ones come. */
    @Override
    public boolean reloadCommandAliases() {
        var map = Layer.server.commandMap;
        map.getKnownCommands().values().removeIf(c -> c instanceof FormattedCommandAlias);
        map.registerServerAliases();
        if (Commands.register()) {
            Commands.updateAll();
        }
        return true;
    }
}
