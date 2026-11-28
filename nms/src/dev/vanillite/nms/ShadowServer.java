// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import java.util.Optional;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.TextFilter;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;

/**
 * The one {@code MinecraftServer} plugins see ({@code MinecraftServer.getServer()},
 * {@code CraftServer.getServer()}): created without its constructor, with the registries, the
 * levels and the player list filled in. It runs no world and no tick; what it reports comes from
 * Vanillite.
 */
final class ShadowServer extends DedicatedServer {
    private volatile ServerScoreboard scoreboard;

    private ShadowServer() {
        super(null, null, null, null, Optional.empty(), null, null, null, null, null);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public boolean isSameThread() {
        return Nms.host().isServerThread();
    }

    @Override
    public GameType getDefaultGameType() {
        return GameType.SURVIVAL;
    }

    @Override
    public GameType getForcedGameType() {
        return null;
    }

    @Override
    public TextFilter createTextFilterForPlayer(ServerPlayer player) {
        return TextFilter.DUMMY;
    }

    @Override
    public RecipeManager getRecipeManager() {
        return Nms.resources().getRecipeManager();
    }

    @Override
    public net.minecraft.server.ReloadableServerRegistries.Holder reloadableRegistries() {
        return Nms.fullRegistries();
    }

    @Override
    public int getTickCount() {
        return Nms.host().tickCount();
    }

    @Override
    public int getPlayerCount() {
        return getPlayerList().getPlayerCount();
    }

    @Override
    public ServerScoreboard getScoreboard() {
        ServerScoreboard s = scoreboard;
        if (s == null) {
            synchronized (this) {
                if (scoreboard == null) {
                    scoreboard = new ServerScoreboard(this);
                }
                s = scoreboard;
            }
        }
        return s;
    }

    @Override
    public boolean isSingleplayerOwner(net.minecraft.server.players.NameAndId nameAndId) {
        return false;
    }

    @Override
    public net.minecraft.server.permissions.LevelBasedPermissionSet getProfilePermissions(
            net.minecraft.server.players.NameAndId nameAndId) {
        int level = Math.clamp(Nms.host().opLevel(nameAndId.id()), 0, 4);
        return net.minecraft.server.permissions.LevelBasedPermissionSet.forLevel(
                net.minecraft.server.permissions.PermissionLevel.values()[level]);
    }

    @Override
    public boolean isDedicatedServer() {
        return true;
    }

    @Override
    public boolean isRunning() {
        return true;
    }
}
