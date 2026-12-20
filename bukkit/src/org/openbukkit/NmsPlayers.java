// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.UUID;
import org.bukkit.Location;
import org.openbukkit.nms.NmsHost;

/** What a player's mirror ({@code CraftPlayer.getHandle()} in NMS mode) shows of the player. */
final class NmsPlayers {
    private NmsPlayers() {}

    /** The values for the mirror of online player {@code p}. */
    static NmsHost.Player of(VPlayer p, UUID uuid) {
        if (Ctx.asyncTask() && !p.ended()) {
            // A plugin's own thread (a tab list plugin's getHandle): each read below would wait
            // for the player's world on its own. One wait for all, so the thread does not ask the
            // world again right after it was served, which an exclusive task (a plugin reload
            // waiting for that thread) would hold until the call times out.
            try {
                return p.onOwner(() -> of(p, uuid, true));
            } catch (RuntimeException e) {
                return of(p, uuid, false);
            }
        }
        return of(p, uuid, true);
    }

    /** What the mirror shows of {@code p}; {@code read}: false for what failed reads give. */
    private static NmsHost.Player of(VPlayer p, UUID uuid, boolean read) {
        Location at = null;
        int mode = 0;
        int ping = 0;
        int view = 2;
        boolean invisible = false;
        boolean glowing = false;
        if (read) {
            try {
                at = p.getLocation();
            } catch (RuntimeException e) {
                // the player's world as below
            }
            try {
                mode = p.getGameMode().getValue();
                ping = p.getPing();
                view = p.getClientViewDistance();
                invisible = p.isInvisible();
                glowing = p.isGlowing();
            } catch (RuntimeException e) {
                mode = 0;
                ping = 0;
                view = 2;
                invisible = false;
                glowing = false;
            }
        }
        if (at == null) {
            at = new Location(p.getWorld(), 0, 0, 0);
        }
        ClientEvents.Options o = p.options();
        var client = new net.minecraft.server.level.ClientInformation(
                o.locale(),
                o.viewDistance(),
                net.minecraft.world.entity.player.ChatVisiblity.STREAM_CODEC.byId(o.chatVisibility()),
                o.chatColors(),
                o.skinParts(),
                o.mainHand() == org.bukkit.inventory.MainHand.LEFT
                        ? net.minecraft.world.entity.HumanoidArm.LEFT
                        : net.minecraft.world.entity.HumanoidArm.RIGHT,
                o.textFiltering(),
                o.listings(),
                net.minecraft.server.level.ParticleStatus.STREAM_CODEC.byId(o.particles()));
        return new NmsHost.Player(
                uuid,
                p.getName(),
                p.getEntityId(),
                ((VWorld) at.getWorld()).dimensionKey(),
                at.getX(),
                at.getY(),
                at.getZ(),
                at.getYaw(),
                at.getPitch(),
                mode,
                ping,
                null,
                null,
                view,
                client,
                invisible,
                glowing);
    }
}
