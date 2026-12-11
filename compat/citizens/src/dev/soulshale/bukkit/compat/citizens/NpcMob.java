// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.citizens;

import dev.soulshale.bukkit.Npcs;
import dev.soulshale.bukkit.VEntity;
import dev.soulshale.bukkit.VWorld;
import java.util.UUID;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.npc.ai.NPCHolder;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;

/**
 * A Citizens NPC as a Soulshale entity: a mob of the NPC's type spawned with {@code npc_spawn}.
 * The layer's entity class of its type (a zombie NPC is a {@code Zombie}) is generated on top,
 * so plugins' {@code instanceof} checks and the NPC lookup ({@link NPCHolder}) work.
 */
public abstract class NpcMob extends VEntity implements NPCHolder {
    NPC npc;
    EntityType type;
    /** Where it spawns ({@link #spawnAt}). */
    Location spawnAt;
    boolean spawned;
    /** Whether its Vanilla AI runs (Citizens' {@code useMinecraftAI}). */
    boolean ai;

    protected NpcMob(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public NPC getNPC() {
        return npc;
    }

    @Override
    public EntityType getType() {
        return type;
    }

    /** The NPC's profile for a player NPC; null for a mob. */
    String profileName() {
        return null;
    }

    /** The NPC's profile properties as JSON for a player NPC. */
    String profileProperties() {
        return "";
    }

    /** Adds the NPC to its world; false when the server refuses. */
    boolean spawn() {
        Npcs.register(this);
        String key = type == EntityType.PLAYER ? "minecraft:player" : type.getKey().toString();
        ai = npc != null && npc.useMinecraftAI();
        spawned = Npcs.spawn(spawnAt, getUniqueId(), key, profileName(), profileProperties(), false, ai);
        if (!spawned) {
            Npcs.unregister(this);
        } else {
            cacheLocation(spawnAt);
        }
        return spawned;
    }

    /** Removes the NPC from its world. */
    void despawn() {
        if (spawned) {
            spawned = false;
            // A respawned NPC's new entity has the same UUID: only this one's is removed.
            if (Npcs.current(this)) {
                Npcs.remove(this);
            }
        }
        Npcs.unregister(this);
    }

    @Override
    public boolean isValid() {
        return spawned && Npcs.get(this, dev.soulshale.jvm.abi.SoulEntities.prop.NETWORK_ID, -1) > 0;
    }

    @Override
    public void remove() {
        despawn();
    }

    /** The height of its eyes above its feet: Vanilla's default of 85 % of its height. */
    public double getEyeHeight() {
        return Npcs.get(this, dev.soulshale.jvm.abi.SoulEntities.prop.HEIGHT, 1.8) * 0.85;
    }

    public double getEyeHeight(boolean ignorePose) {
        return getEyeHeight();
    }

    public Location getEyeLocation() {
        Location at = getLocation();
        at.setY(at.getY() + getEyeHeight());
        at.setYaw((float) Npcs.get(this, dev.soulshale.jvm.abi.SoulEntities.prop.HEAD_YAW, at.getYaw()));
        return at;
    }

    /** Citizens' spawn protection: kept here, the server's own hurt cooldown stays Vanilla's. */
    private int noDamageTicks;

    public int getNoDamageTicks() {
        return noDamageTicks;
    }

    public void setNoDamageTicks(int ticks) {
        noDamageTicks = ticks;
    }
}
