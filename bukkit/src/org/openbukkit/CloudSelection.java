// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.EntitySelectorArgumentResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.EntityArgument;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * A parsed entity selector (Paper's selector argument resolver) in the form cloud's command
 * framework reads Minecraft's {@code EntitySelector} in, NMS mode only
 * ({@code net.minecraft.commands.synchronization.ArgumentTypeInfos}): the public methods that
 * take the command source (cloud's native sender, {@link PaperSource}) and return one or a list
 * of holders whose {@code getBukkitEntity()} is the entity, typed Player for players.
 */
public final class CloudSelection {
    private final Object resolver;

    CloudSelection(Object resolver) {
        this.resolver = resolver;
    }

    /** A selected entity (cloud calls this class's {@code getBukkitEntity} on players too, as on Mojang's entities). */
    public static class Found {
        private final Entity entity;

        Found(Entity entity) {
            this.entity = entity;
        }

        public Entity getBukkitEntity() {
            return entity;
        }
    }

    /** A selected player. */
    public static final class FoundPlayer extends Found {
        FoundPlayer(Player player) {
            super(player);
        }

        @Override
        public Player getBukkitEntity() {
            return (Player) super.getBukkitEntity();
        }
    }

    private List<? extends Entity> resolve(PaperSource source) throws CommandSyntaxException {
        return switch (resolver) {
            case PlayerSelectorArgumentResolver r -> r.resolve(source);
            case EntitySelectorArgumentResolver r -> r.resolve(source);
            default -> List.of();
        };
    }

    private List<Player> players(PaperSource source) throws CommandSyntaxException {
        List<Player> out = new ArrayList<>();
        for (Entity e : resolve(source)) {
            if (e instanceof Player p) {
                out.add(p);
            }
        }
        return out;
    }

    public Found findSingleEntity(PaperSource source) throws CommandSyntaxException {
        List<? extends Entity> found = resolve(source);
        if (found.isEmpty()) {
            throw EntityArgument.NO_ENTITIES_FOUND.create();
        }
        return new Found(found.getFirst());
    }

    public FoundPlayer findSinglePlayer(PaperSource source) throws CommandSyntaxException {
        List<Player> found = players(source);
        if (found.isEmpty()) {
            throw EntityArgument.NO_PLAYERS_FOUND.create();
        }
        return new FoundPlayer(found.getFirst());
    }

    public List<Found> findEntities(PaperSource source) throws CommandSyntaxException {
        return resolve(source).stream().map(Found::new).toList();
    }

    public List<FoundPlayer> findPlayers(PaperSource source) throws CommandSyntaxException {
        return players(source).stream().map(FoundPlayer::new).toList();
    }
}
