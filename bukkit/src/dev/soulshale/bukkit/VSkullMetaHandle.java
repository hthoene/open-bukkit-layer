// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import java.util.UUID;

/**
 * A player head's meta in NMS mode: plugins with Minecraft internals set the owner by reflection
 * through a {@code void (GameProfile)} method of the meta, as on Paper (ZIP-Backpacks), or read
 * and set Paper's {@code profile} field and {@code setProfile(ResolvableProfile)} on the meta's
 * own class (EconomyShopGUI). Separate from {@link VSkullMeta} so that reflection over the meta's
 * methods works without Mojang's types.
 */
public abstract class VSkullMetaHandle extends VSkullMeta {
    protected VSkullMetaHandle() {}

    /**
     * Paper's field of the owner as Mojang's resolvable profile, null without an owner: kept
     * current with the meta ({@link #profileChanged}) and declared again on the meta's class.
     */
    @Impl.Mirrored
    net.minecraft.world.item.component.ResolvableProfile profile;

    @SuppressWarnings("unused")
    private void setProfile(com.mojang.authlib.GameProfile profile) {
        if (profile == null) {
            setPlayerProfile(null);
            return;
        }
        UUID id = profile.id() == null || profile.id().equals(NIL) ? null : profile.id();
        String name = profile.name() == null || profile.name().isEmpty() ? null : profile.name();
        PlayerProfile p = VProfile.create(id, name);
        for (com.mojang.authlib.properties.Property prop : profile.properties().values()) {
            p.setProperty(new ProfileProperty(prop.name(), prop.value(), prop.signature()));
        }
        setPlayerProfile(p);
    }

    /** Paper's setter of the owner as Mojang's resolvable profile (its partial profile counts). */
    @Impl.Mirrored
    public void setProfile(net.minecraft.world.item.component.ResolvableProfile profile) {
        setProfile(profile == null ? null : profile.partialProfile());
    }

    private static final UUID NIL = new UUID(0, 0);

    @Override
    void profileChanged() {
        PlayerProfile p = getPlayerProfile();
        if (p == null) {
            profile = null;
        } else {
            com.google.common.collect.ImmutableMultimap.Builder<String, com.mojang.authlib.properties.Property> props =
                    com.google.common.collect.ImmutableMultimap.builder();
            for (ProfileProperty pp : p.getProperties()) {
                props.put(pp.getName(), new com.mojang.authlib.properties.Property(pp.getName(), pp.getValue(), pp.getSignature()));
            }
            // As Vanilla's partial profiles: no id is the nil UUID, no name the empty one.
            profile = net.minecraft.world.item.component.ResolvableProfile.createResolved(new com.mojang.authlib.GameProfile(
                    p.getId() == null ? NIL : p.getId(), p.getName() == null ? "" : p.getName(),
                    new com.mojang.authlib.properties.PropertyMap(props.build())));
        }
        Impl.mirror(this);
    }

    @Override
    public VSkullMetaHandle clone() {
        VSkullMetaHandle copy = (VSkullMetaHandle) super.clone();
        copy.profileChanged();
        return copy;
    }
}
