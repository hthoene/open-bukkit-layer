// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import org.bukkit.permissions.PermissibleBase;
import org.bukkit.permissions.ServerOperator;

/**
 * Compatibility name of every entity: {@code getHandle()} (in {@link CraftEntityHandle}) is the
 * entity's mirror, an instance of Mojang's class for its type (NMS mode). The build removes the
 * bridge methods javac adds for the covariant {@code getHandle()} of the subclasses: without them
 * the JVM verifier would load Mojang's classes as soon as a player object exists; this one
 * implementation serves every descriptor.
 *
 * <p>Entities that are not players share one {@link PermissibleBase} with the defaults, as on
 * Paper: the static field {@code perm} and method {@code getPermissibleBase()}, which permission
 * plugins (LuckPerms) read and replace by reflection.
 */
public abstract class CraftEntity extends CraftEntityHandle {
    private static PermissibleBase perm;

    protected CraftEntity() {}

    private static PermissibleBase getPermissibleBase() {
        if (perm == null) {
            perm = new PermissibleBase(new ServerOperator() {
                @Override
                public boolean isOp() {
                    return false;
                }

                @Override
                public void setOp(boolean value) {}
            });
        }
        return perm;
    }

    /** The permissions of entities that are not players (see the class comment). */
    protected static PermissibleBase entityPermissible() {
        return getPermissibleBase();
    }
}
