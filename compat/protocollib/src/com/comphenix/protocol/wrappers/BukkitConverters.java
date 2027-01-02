// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import com.comphenix.protocol.reflect.EquivalentConverter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.openbukkit.MojangValues;
import org.openbukkit.NmsMode;
import org.openbukkit.compat.protocollib.Handles;
import org.openbukkit.compat.protocollib.Packets;

/**
 * Converters between Mojang's objects and Bukkit's or ProtocolLib's. Outside NMS mode, where
 * packets hold Bukkit's objects, those go through as they are.
 */
public class BukkitConverters {
    public BukkitConverters() {}

    private static <T> EquivalentConverter<T> wrapper(Class<T> type, java.util.function.Function<Object, T> wrap) {
        return Converters.ignoreNull(Converters.handle(w -> ((AbstractWrapper) w).getHandle(), wrap, type));
    }

    public static <T> EquivalentConverter<List<T>> getListConverter(EquivalentConverter<T> itemConverter) {
        return Converters.collection(itemConverter, List.class, list -> list, ArrayList::new);
    }

    public static <T> EquivalentConverter<Set<T>> getSetConverter(EquivalentConverter<T> itemConverter) {
        return Converters.collection(itemConverter, Set.class, HashSet::new, HashSet::new);
    }

    public static EquivalentConverter<WrappedGameProfile> getWrappedGameProfileConverter() {
        return wrapper(WrappedGameProfile.class, WrappedGameProfile::fromHandle);
    }

    public static EquivalentConverter<WrappedChatComponent> getWrappedChatComponentConverter() {
        return wrapper(WrappedChatComponent.class, WrappedChatComponent::fromHandle);
    }

    public static EquivalentConverter<WrappedBlockData> getWrappedBlockDataConverter() {
        return wrapper(WrappedBlockData.class, WrappedBlockData::fromHandle);
    }

    public static EquivalentConverter<WrappedDataValue> getDataValueConverter() {
        return wrapper(WrappedDataValue.class, WrappedDataValue::new);
    }

    public static EquivalentConverter<WrappedWatchableObject> getWatchableObjectConverter() {
        return wrapper(WrappedWatchableObject.class, WrappedWatchableObject::new);
    }

    public static EquivalentConverter<Vector> getVectorConverter() {
        return Converters.ignoreNull(
                Converters.handle(Handles::vec3, v -> v instanceof Vector own ? own : Handles.vector(v), Vector.class));
    }

    public static EquivalentConverter<ItemStack> getItemStackConverter() {
        return Converters.ignoreNull(Converters.handle(
                item -> NmsMode.attached() ? NmsMode.toMojang(item) : item,
                item -> item instanceof ItemStack own ? own : NmsMode.toBukkit(item, false),
                ItemStack.class));
    }

    public static EquivalentConverter<Entity> getEntityConverter(World world) {
        return Converters.handle(
                entity -> entity == null ? -1 : entity.getEntityId(),
                id -> id == null || (Integer) id < 0 ? null : Packets.entity(world, (Integer) id),
                Entity.class);
    }

    public static EquivalentConverter<DamageType> getDamageTypeConverter() {
        return registered("damage_type", Registry.DAMAGE_TYPE, DamageType.class);
    }

    public static EquivalentConverter<PotionEffectType> getEffectTypeConverter() {
        return registered("mob_effect", Registry.EFFECT, PotionEffectType.class);
    }

    public static EquivalentConverter<Sound> getSoundConverter() {
        return registered("sound_event", Registry.SOUNDS, Sound.class);
    }

    /** Mojang's entries of a registry (or holders of them) and Bukkit's of the same key. */
    private static <T extends Keyed> EquivalentConverter<T> registered(
            String name, Registry<T> registry, Class<T> type) {
        return Converters.ignoreNull(Converters.handle(
                value -> MojangValues.ready() ? NmsMode.registryValue(name, registry.getKey(value)) : value,
                generic -> {
                    if (type.isInstance(generic)) {
                        return type.cast(generic);
                    }
                    NamespacedKey key = NmsMode.registryKey(name, MojangValues.held(generic));
                    return key == null ? null : registry.get(key);
                },
                type));
    }
}
