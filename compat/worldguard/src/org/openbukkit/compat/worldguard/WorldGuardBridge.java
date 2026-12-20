// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.openbukkit.NativeServices;
import org.openbukkit.abi.SoulServices;

/**
 * WorldGuard's regions answer the protection queries of native plugins, started by the layer when
 * WorldGuard is enabled. WorldGuard only denies: where its regions allow an action (or none
 * applies) it abstains, so native protection providers of a lower priority are still asked. A
 * query without a player abstains (WorldGuard decides those by its own flags of each cause).
 * WorldGuard has no hook for other plugins' answers, so the other direction is the native
 * provider's own enforcement: the events it cancels are cancelled for Paper plugins too.
 */
public final class WorldGuardBridge {
    private WorldGuardBridge() {}

    private static final int ABSTAIN = SoulServices.PROTECTION_ANSWER_ABSTAIN;
    private static final int DENY = SoulServices.PROTECTION_ANSWER_DENY;

    /** WorldGuard is enabled: its regions answer native plugins. */
    public static void enable(Plugin worldGuard) {
        NativeServices.provideProtection(WorldGuardBridge::check, SoulServices.SERVICE_PRIORITY_NORMAL);
    }

    /** WorldGuard is disabled. */
    public static void disable(Plugin worldGuard) {
        NativeServices.withdrawProtection();
    }

    private static int check(UUID player, int action, World world, int x, int y, int z, UUID target) {
        if (player == null) {
            return ABSTAIN;
        }
        Player online = Bukkit.getPlayer(player);
        LocalPlayer who = online != null
                ? WorldGuardPlugin.inst().wrapPlayer(online)
                : WorldGuardPlugin.inst().wrapOfflinePlayer(Bukkit.getOfflinePlayer(player));
        var platform = WorldGuard.getInstance().getPlatform();
        if (platform.getSessionManager().hasBypass(who, BukkitAdapter.adapt(world))) {
            return ABSTAIN;
        }
        RegionQuery query = platform.getRegionContainer().createQuery();
        var at = BukkitAdapter.adapt(new Location(world, x + 0.5, y, z + 0.5));
        boolean allowed = switch (action) {
            case SoulServices.PROTECTION_ACTION_PLACE -> query.testBuild(at, who, Flags.BLOCK_PLACE);
            case SoulServices.PROTECTION_ACTION_BREAK -> query.testBuild(at, who, Flags.BLOCK_BREAK);
            case SoulServices.PROTECTION_ACTION_INTERACT -> query.testBuild(at, who, Flags.INTERACT);
            case SoulServices.PROTECTION_ACTION_DAMAGE ->
                target != null && Bukkit.getPlayer(target) != null
                        ? query.testState(at, who, Flags.PVP)
                        : query.testBuild(at, who, Flags.DAMAGE_ANIMALS);
            case SoulServices.PROTECTION_ACTION_ENTER -> query.testState(at, who, Flags.ENTRY);
            default -> true;
        };
        return allowed ? ABSTAIN : DENY;
    }
}
