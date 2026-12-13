// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.List;
import org.bukkit.Location;
import org.openbukkit.jvm.Native;

/**
 * Members Paper adds to Mojang's classes ({@code org.openbukkit.nms.boot.MojangLoader} adds
 * them at load time, so this code, compiled against Mojang's own classes, reaches them by
 * handle); a plugin's container or menu may override them.
 */
final class NmsPaperMembers {
    private NmsPaperMembers() {}

    static final java.lang.invoke.MethodHandle BUKKIT_VIEW, VIEWERS, OWNER, LOCATION, SET_MAX_STACK, ON_OPEN, ON_CLOSE;
    static final java.lang.reflect.Field MENU_OWNER;
    /** Paper's {@code AbstractContainerMenu.checkReachable}. */
    static final java.lang.reflect.Field CHECK_REACHABLE;

    static {
        var lookup = java.lang.invoke.MethodHandles.publicLookup();
        Class<?> container = net.minecraft.world.Container.class;
        Class<?> human = org.bukkit.craftbukkit.entity.CraftHumanEntity.class;
        try {
            BUKKIT_VIEW = lookup.findVirtual(
                    net.minecraft.world.inventory.AbstractContainerMenu.class,
                    "getBukkitView",
                    java.lang.invoke.MethodType.methodType(org.bukkit.inventory.InventoryView.class));
            VIEWERS = lookup.findVirtual(container, "getViewers", java.lang.invoke.MethodType.methodType(List.class));
            OWNER = lookup.findVirtual(
                    container,
                    "getOwner",
                    java.lang.invoke.MethodType.methodType(org.bukkit.inventory.InventoryHolder.class));
            LOCATION = lookup.findVirtual(
                    container, "getLocation", java.lang.invoke.MethodType.methodType(Location.class));
            SET_MAX_STACK = lookup.findVirtual(
                    container, "setMaxStackSize", java.lang.invoke.MethodType.methodType(void.class, int.class));
            ON_OPEN =
                    lookup.findVirtual(container, "onOpen", java.lang.invoke.MethodType.methodType(void.class, human));
            ON_CLOSE =
                    lookup.findVirtual(container, "onClose", java.lang.invoke.MethodType.methodType(void.class, human));
            MENU_OWNER = net.minecraft.world.inventory.InventoryMenu.class.getDeclaredField("owner");
            MENU_OWNER.setAccessible(true);
            CHECK_REACHABLE = net.minecraft.world.inventory.AbstractContainerMenu.class.getField("checkReachable");
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static Object call(java.lang.invoke.MethodHandle handle, Object... args) {
        try {
            return handle.invokeWithArguments(args);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    static Object get(java.lang.reflect.Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static void set(java.lang.reflect.Field field, Object owner, Object value) {
        try {
            field.set(owner, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
