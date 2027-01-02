// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.game.VecDelta;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.openbukkit.nms.Nms;

/** The part of {@link MojangValues} that names Mojang's classes. */
final class NmsValues {
    private NmsValues() {}

    static boolean ready() {
        return Nms.registries() != null;
    }

    static MojangValues.Kind kind(Object value) {
        return switch (value) {
            case Component c -> MojangValues.Kind.COMPONENT;
            case BlockState s -> MojangValues.Kind.BLOCK_STATE;
            case GameProfile p -> MojangValues.Kind.PROFILE;
            case Property p -> MojangValues.Kind.PROPERTY;
            case EntityDataSerializer<?> s -> MojangValues.Kind.SERIALIZER;
            case EntityDataAccessor<?> a -> MojangValues.Kind.ACCESSOR;
            case SynchedEntityData.DataValue<?> v -> MojangValues.Kind.DATA_VALUE;
            case Vec3 v -> MojangValues.Kind.VEC3;
            case Holder<?> h when h.isBound() && h.value() instanceof DamageType -> MojangValues.Kind.DAMAGE_TYPE;
            case PositionMoveRotation p -> MojangValues.Kind.POSITION_MOVE_ROTATION;
            case PositionPath p -> MojangValues.Kind.POSITION_PATH;
            case VecDelta d -> MojangValues.Kind.VEC_DELTA;
            default -> null;
        };
    }

    static Class<?> type(MojangValues.Kind kind) {
        return switch (kind) {
            case COMPONENT -> Component.class;
            case BLOCK_STATE -> BlockState.class;
            case PROFILE -> GameProfile.class;
            case PROPERTY -> Property.class;
            case SERIALIZER -> EntityDataSerializer.class;
            case ACCESSOR -> EntityDataAccessor.class;
            case DATA_VALUE -> SynchedEntityData.DataValue.class;
            case VEC3 -> Vec3.class;
            case DAMAGE_TYPE -> Holder.class;
            case POSITION_MOVE_ROTATION -> PositionMoveRotation.class;
            case POSITION_PATH -> PositionPath.class;
            case VEC_DELTA -> VecDelta.class;
        };
    }

    static Object decode(MojangValues.Kind kind, byte[] wire) {
        return read(wire, buf -> switch (kind) {
            case VEC3 -> Vec3.STREAM_CODEC.decode(buf);
            case DAMAGE_TYPE -> DamageType.STREAM_CODEC.decode(buf);
            case POSITION_MOVE_ROTATION -> PositionMoveRotation.STREAM_CODEC.decode(buf);
            case POSITION_PATH -> PositionPath.STREAM_CODEC.decode(buf);
            case VEC_DELTA -> VecDelta.read(buf, buf.readVarInt());
            default -> throw new IllegalArgumentException(kind.name());
        });
    }

    @SuppressWarnings("unchecked")
    static byte[] encode(Object value) {
        return write(buf -> {
            switch (value) {
                case Vec3 v -> Vec3.STREAM_CODEC.encode(buf, v);
                case Holder<?> h -> DamageType.STREAM_CODEC.encode(buf, (Holder<DamageType>) h);
                case PositionMoveRotation p -> PositionMoveRotation.STREAM_CODEC.encode(buf, p);
                case PositionPath p -> PositionPath.STREAM_CODEC.encode(buf, p);
                case VecDelta d -> VecDelta.write(buf.writeVarInt(d.stepCount()), d);
                default -> throw new IllegalArgumentException(value.getClass().getName());
            }
        });
    }

    static Object holder(Object value) {
        return Nms.registries()
                .registries()
                .map(r -> holder(r.value(), value))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No registry has " + value));
    }

    @SuppressWarnings("unchecked")
    private static <T> Optional<Holder<T>> holder(Registry<T> registry, Object value) {
        return registry.getResourceKey((T) value).flatMap(registry::get);
    }

    static Object held(Object holder) {
        return holder instanceof Holder<?> h ? h.value() : holder;
    }

    /** Null for bytes that do not decode. */
    private static <T> T read(byte[] wire, Function<RegistryFriendlyByteBuf, T> codec) {
        try {
            return codec.apply(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(wire), Nms.registries()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static byte[] write(Consumer<RegistryFriendlyByteBuf> codec) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), Nms.registries());
        codec.accept(buf);
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }

    static Object component(byte[] nbt) {
        return read(nbt, ComponentSerialization.TRUSTED_STREAM_CODEC::decode);
    }

    static byte[] componentNbt(Object component) {
        return write(buf -> ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, (Component) component));
    }

    static Object blockState(int id) {
        return NmsBridge.blockState(id);
    }

    static int blockStateId(Object state) {
        return Block.getId((BlockState) state);
    }

    static Object profile(MojangValues.Profile profile) {
        ImmutableMultimap.Builder<String, Property> properties = ImmutableMultimap.builder();
        for (MojangValues.Property p : profile.properties()) {
            properties.put(p.name(), property(p));
        }
        return new GameProfile(profile.id(), profile.name(), new PropertyMap(properties.build()));
    }

    static MojangValues.Profile readProfile(Object profile) {
        GameProfile p = (GameProfile) profile;
        List<MojangValues.Property> properties = new ArrayList<>();
        p.properties().values().forEach(v -> properties.add(readProperty(v)));
        return new MojangValues.Profile(p.id(), p.name(), properties);
    }

    static Property property(MojangValues.Property property) {
        return new Property(property.name(), property.value(), property.signature());
    }

    static MojangValues.Property readProperty(Object property) {
        Property p = (Property) property;
        return new MojangValues.Property(p.name(), p.value(), p.signature());
    }

    static Object serializer(int id) {
        return EntityDataSerializers.getSerializer(id);
    }

    static int serializerId(Object serializer) {
        return EntityDataSerializers.getSerializedId((EntityDataSerializer<?>) serializer);
    }

    static Object accessor(int index, int serializer) {
        EntityDataSerializer<?> s = EntityDataSerializers.getSerializer(serializer);
        return s == null ? null : new EntityDataAccessor<>(index, s);
    }

    static int[] readAccessor(Object accessor) {
        EntityDataAccessor<?> a = (EntityDataAccessor<?>) accessor;
        return new int[] {a.id(), serializerId(a.serializer())};
    }

    static Object dataValue(byte[] wire) {
        return read(wire, buf -> SynchedEntityData.DataValue.read(buf, buf.readUnsignedByte()));
    }

    static byte[] dataValueBytes(Object value) {
        return write(((SynchedEntityData.DataValue<?>) value)::write);
    }
}
