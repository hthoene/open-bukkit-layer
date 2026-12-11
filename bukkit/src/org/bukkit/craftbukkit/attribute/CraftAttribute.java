// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.attribute;

import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.openbukkit.NmsMode;

/** Compatibility name: Bukkit's attributes and Mojang's, by registry key (NMS mode). */
public final class CraftAttribute {
    private CraftAttribute() {}

    public static net.minecraft.world.entity.ai.attributes.Attribute bukkitToMinecraft(Attribute attribute) {
        NmsMode.require("CraftAttribute.bukkitToMinecraft");
        return (net.minecraft.world.entity.ai.attributes.Attribute)
                NmsMode.registryValue("attribute", attribute.getKey());
    }

    @SuppressWarnings("unchecked")
    public static net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> bukkitToMinecraftHolder(
            Attribute attribute) {
        NmsMode.require("CraftAttribute.bukkitToMinecraftHolder");
        return (net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>)
                NmsMode.registryHolder("attribute", attribute.getKey());
    }

    public static Attribute minecraftToBukkit(net.minecraft.world.entity.ai.attributes.Attribute attribute) {
        NmsMode.require("CraftAttribute.minecraftToBukkit");
        return Registry.ATTRIBUTE.get(NmsMode.registryKey("attribute", attribute));
    }

    public static Attribute minecraftHolderToBukkit(
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        return minecraftToBukkit(attribute.value());
    }
}
