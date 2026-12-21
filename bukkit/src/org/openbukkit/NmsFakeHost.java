// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.util.UUID;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;
import org.openbukkit.nms.NmsHost;

/**
 * {@link NmsBridge}'s part for players without a client: a bot plugin's own players, placed and
 * removed through Soulshale's {@code soulshale.fakeplayers}, and the packets their listeners get.
 */
abstract class NmsFakeHost implements NmsHost {
    @Override
    public int placeFake(
            UUID id,
            String name,
            String properties,
            String dimension,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            int viewDistance) {
        if (!SoulFakePlayers.available()) {
            return FAKE_UNSUPPORTED;
        }
        VWorld world = null;
        for (org.bukkit.World w : Layer.server.getWorlds()) {
            if (((VWorld) w).dimensionKey().equals(dimension)) {
                world = (VWorld) w;
            }
        }
        if (world == null) {
            return SoulCore.STATUS_NOT_FOUND;
        }
        var s = Native.scratch();
        MemorySegment spec = s.alloc(SoulFakePlayers.FakePlayerSpec.SIZE);
        spec.set(JAVA_INT, SoulFakePlayers.FakePlayerSpec.size, (int) SoulFakePlayers.FakePlayerSpec.SIZE);
        spec.asSlice(SoulFakePlayers.FakePlayerSpec.id, SoulCore.Uuid.SIZE).copyFrom(s.uuid(id));
        spec.asSlice(SoulFakePlayers.FakePlayerSpec.name, SoulCore.Str.SIZE).copyFrom(s.str(name));
        spec.asSlice(SoulFakePlayers.FakePlayerSpec.properties, SoulCore.Str.SIZE)
                .copyFrom(s.str(properties));
        spec.asSlice(SoulFakePlayers.FakePlayerSpec.at, SoulCore.Location.SIZE)
                .copyFrom(s.location(world.handle, x, y, z, yaw, pitch));
        spec.set(JAVA_INT, SoulFakePlayers.FakePlayerSpec.view_distance, viewDistance);
        return SoulFakePlayers.place(Ctx.current(), spec);
    }

    @Override
    public boolean removeFake(UUID id) {
        return SoulFakePlayers.available()
                && SoulFakePlayers.remove(Ctx.current(), Native.scratch().uuid(id)) == SoulCore.STATUS_OK;
    }

    @Override
    public byte[] takeFakePacket(UUID id) {
        if (SoulFakePlayers.hostMinor() < 1) {
            return null;
        }
        var s = Native.scratch();
        MemorySegment out = Native.sink(s);
        if (SoulFakePlayers.take_packet(Ctx.current(), s.uuid(id), out) != SoulCore.STATUS_OK) {
            return null;
        }
        byte[] body = Native.sunkBytes();
        return body.length == 0 ? null : body;
    }

    @Override
    public boolean receivePacket(UUID player, byte[] body) {
        var s = Native.scratch();
        return SoulNetwork.receive(Native.plugin, s.uuid(player), NmsBridge.bytes(s, body), 0) == SoulCore.STATUS_OK;
    }
}
