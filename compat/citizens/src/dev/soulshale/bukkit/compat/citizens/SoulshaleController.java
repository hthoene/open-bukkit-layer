// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.citizens;

import dev.soulshale.bukkit.Npcs;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.trait.trait.MobType;
import net.citizensnpcs.npc.AbstractEntityController;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

/**
 * The entity controller of every NPC type: the entity is a Soulshale NPC ({@link NpcMob},
 * {@link NpcHuman} for players), spawned when Citizens adds it to the world
 * ({@code NMSBridge.addEntityToWorld}).
 */
public final class SoulshaleController extends AbstractEntityController {
    @Override
    protected Entity createEntity(Location at, NPC npc) {
        EntityType type = npc.getOrAddTrait(MobType.class).getType();
        NpcMob entity;
        if (type == EntityType.PLAYER) {
            NpcHuman human = Npcs.create(NpcHuman.class, at.getWorld(), npc.getMinecraftUniqueId(),
                    org.bukkit.entity.Player.class);
            human.name = profileName(npc);
            entity = human;
        } else {
            Class<?> api = type.getEntityClass();
            entity = api != null && api.isInterface()
                    ? Npcs.create(NpcMob.class, at.getWorld(), npc.getMinecraftUniqueId(), api)
                    : Npcs.create(NpcMob.class, at.getWorld(), npc.getMinecraftUniqueId());
            entity.type = type;
        }
        entity.npc = npc;
        entity.spawnAt = at.clone();
        entity.cacheLocation(at);
        if (entity instanceof NpcHuman human) {
            // The skin Citizens has for the NPC (cached in its data) is in the profile it spawns with.
            net.citizensnpcs.npc.skin.Skin skin = net.citizensnpcs.npc.skin.Skin.get(human, false);
            if (skin != null) {
                skin.apply(human);
            }
        }
        return entity;
    }

    /** A profile name of the NPC's name: without colours, at most 16 characters, never empty. */
    private static String profileName(NPC npc) {
        String name = ChatColor.stripColor(npc.getName());
        name = name == null ? "" : name.replaceAll("[^A-Za-z0-9_ ]", "").strip();
        if (name.length() > 16) {
            name = name.substring(0, 16);
        }
        return name.isEmpty() ? "NPC" : name;
    }
}
