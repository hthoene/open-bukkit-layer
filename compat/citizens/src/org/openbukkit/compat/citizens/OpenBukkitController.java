// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.citizens;

import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.trait.trait.MobType;
import net.citizensnpcs.npc.AbstractEntityController;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.openbukkit.Npcs;

/**
 * The entity controller of every NPC type: the entity is a Soulshale NPC ({@link NpcMob},
 * {@link NpcHuman} for players), spawned when Citizens adds it to the world
 * ({@code NMSBridge.addEntityToWorld}). Citizens makes a controller of a type from the class it
 * registered for the type, without the type ({@code EntityControllers.createForType}, as for
 * {@code /npc type}): every type gets its own subclass ({@link #forType}).
 */
public class OpenBukkitController extends AbstractEntityController {
    private static final Map<Class<?>, EntityType> TYPES = new ConcurrentHashMap<>();
    private static final Map<EntityType, Class<? extends OpenBukkitController>> CLASSES = new ConcurrentHashMap<>();

    /** The controller class of NPCs of {@code type}: a subclass defined at run time, once. */
    static Class<? extends OpenBukkitController> forType(EntityType type) {
        return CLASSES.computeIfAbsent(type, OpenBukkitController::define);
    }

    private static Class<? extends OpenBukkitController> define(EntityType type) {
        ClassDesc self = ClassDesc.of(OpenBukkitController.class.getName());
        byte[] bytes = ClassFile.of()
                .build(
                        ClassDesc.of(OpenBukkitController.class.getName() + "$" + type.name()),
                        c -> c.withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL | ClassFile.ACC_SUPER)
                                .withSuperclass(self)
                                .withMethodBody(
                                        "<init>",
                                        MethodTypeDesc.of(ConstantDescs.CD_void),
                                        ClassFile.ACC_PUBLIC,
                                        code -> code.aload(0)
                                                .invokespecial(self, "<init>", MethodTypeDesc.of(ConstantDescs.CD_void))
                                                .return_()));
        try {
            Class<? extends OpenBukkitController> made =
                    MethodHandles.lookup().defineClass(bytes).asSubclass(OpenBukkitController.class);
            TYPES.put(made, type);
            return made;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    protected Entity createEntity(Location at, NPC npc) {
        EntityType type =
                TYPES.getOrDefault(getClass(), npc.getOrAddTrait(MobType.class).getType());
        NpcMob entity;
        if (type == EntityType.PLAYER) {
            NpcHuman human = Npcs.create(
                    NpcHuman.class, at.getWorld(), npc.getMinecraftUniqueId(), org.bukkit.entity.Player.class);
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
