// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;

/**
 * A player head's meta in NMS mode: plugins with Minecraft internals set the owner by reflection
 * through a {@code void (GameProfile)} method of the meta, as on Paper (ZIP-Backpacks). Separate
 * from {@link VSkullMeta} so that reflection over the meta's methods works without Mojang's types.
 */
public abstract class VSkullMetaHandle extends VSkullMeta {
    protected VSkullMetaHandle() {}

    @SuppressWarnings("unused")
    private void setProfile(com.mojang.authlib.GameProfile profile) {
        if (profile == null) {
            setPlayerProfile(null);
            return;
        }
        PlayerProfile p = VProfile.create(profile.id(), profile.name());
        for (com.mojang.authlib.properties.Property prop : profile.properties().values()) {
            p.setProperty(new ProfileProperty(prop.name(), prop.value(), prop.signature()));
        }
        setPlayerProfile(p);
    }
}
