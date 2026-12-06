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

/** Server methods of the game systems around commands and data packs. */
public abstract class VServerSystems extends VServerExtra {
    /** A border of no world for {@link org.bukkit.entity.Player#setWorldBorder}. */
    @Override
    public org.bukkit.WorldBorder createWorldBorder() {
        return new VPlayerBorders.Virtual();
    }

    /** Paper's mob goals: plugin goals and the mobs' Vanilla goals through {@code soulshale.ai}. */
    @Override
    public com.destroystokyo.paper.entity.ai.MobGoals getMobGoals() {
        return VMobGoals.INSTANCE;
    }

    /** The data packs: Paper's {@link io.papermc.paper.datapack.DatapackManager}. */
    @Override
    public io.papermc.paper.datapack.DatapackManager getDatapackManager() {
        return VDatapacks.INSTANCE;
    }

    /** {@code initial-enabled-packs} of server.properties: the packs a new world starts with. */
    @Override
    public List<String> getInitialEnabledPacks() {
        return packs("initial-enabled-packs", "vanilla");
    }

    /** {@code initial-disabled-packs} of server.properties. */
    @Override
    public List<String> getInitialDisabledPacks() {
        // Paper splits the raw value: an empty property is one empty entry.
        List<String> packs = packs("initial-disabled-packs", "");
        return packs.isEmpty() ? List.of("") : packs;
    }

    private static List<String> packs(String key, String fallback) {
        java.util.Properties p = new java.util.Properties();
        try (var in = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("server.properties"))) {
            p.load(in);
        } catch (java.io.IOException e) {
            // defaults
        }
        List<String> out = new ArrayList<>();
        for (String id : p.getProperty(key, fallback).split(",")) {
            if (!id.isBlank()) {
                out.add(id.trim());
            }
        }
        return out;
    }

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
