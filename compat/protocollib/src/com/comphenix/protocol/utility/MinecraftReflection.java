// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.utility;

import java.util.Optional;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.MojangValues;
import org.openbukkit.NmsMode;

/**
 * Mojang's and CraftBukkit's classes by what they are. They are there in NMS mode only; without
 * it a class is not found, as ProtocolLib tells it for one a Minecraft version does not have.
 */
public final class MinecraftReflection {
    private static final String MINECRAFT = "net.minecraft";
    private static final String CRAFTBUKKIT = "org.bukkit.craftbukkit";

    private MinecraftReflection() {}

    private static Class<?> type(String name) {
        Class<?> type = MojangValues.type(name);
        if (type == null) {
            throw new RuntimeException("Failed to find NMS class: " + name);
        }
        return type;
    }

    public static String getMinecraftPackage() {
        return MINECRAFT;
    }

    public static String getCraftBukkitPackage() {
        return CRAFTBUKKIT;
    }

    /** The version in CraftBukkit's package name: none, as on Paper. */
    public static String getPackageVersion() {
        return "";
    }

    public static boolean isMojangMapped() {
        return true;
    }

    public static boolean watcherObjectExists() {
        return true;
    }

    public static boolean signUpdateExists() {
        return false;
    }

    /** A class below {@code net.minecraft}; fails for one that is not there. */
    public static Class<?> getMinecraftClass(String className) {
        return getMinecraftClass(className, new String[0]);
    }

    public static Class<?> getMinecraftClass(String className, String... aliases) {
        return getOptionalNMS(className, aliases)
                .orElseThrow(() -> new RuntimeException(
                        aliases.length == 0
                                ? "Failed to find NMS class: " + className
                                : "Unable to find " + className + " (" + String.join(", ", aliases) + ")"));
    }

    public static Optional<Class<?>> getOptionalNMS(String className, String... aliases) {
        return Optional.ofNullable(getNullableNMS(className, aliases));
    }

    public static Class<?> getNullableNMS(String className, String... aliases) {
        Class<?> type = MojangValues.type(MINECRAFT + "." + className);
        for (int i = 0; type == null && i < aliases.length; i++) {
            type = MojangValues.type(MINECRAFT + "." + aliases[i]);
        }
        return type;
    }

    public static Class<?> getCraftBukkitClass(String className) {
        return type(CRAFTBUKKIT + "." + className);
    }

    /** A class of a library by its full name. */
    public static Class<?> getLibraryClass(String className) {
        return getOptionalClass(className)
                .orElseThrow(() -> new RuntimeException("Failed to find class: " + className));
    }

    public static Class<?> getMinecraftLibraryClass(String className) {
        return getLibraryClass(className);
    }

    public static Optional<Class<?>> getOptionalLibraryClass(String className) {
        return getOptionalClass(className);
    }

    public static Optional<Class<?>> getOptionalClass(String className) {
        Class<?> type = MojangValues.type(className);
        if (type == null) {
            try {
                type = Class.forName(className, false, MinecraftReflection.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                return Optional.empty();
            }
        }
        return Optional.of(type);
    }

    public static Class<?> getArrayClass(Class<?> componentType) {
        return componentType.arrayType();
    }

    public static boolean is(Class<?> clazz, Object object) {
        return clazz != null && clazz.isInstance(object);
    }

    public static boolean is(Class<?> clazz, Class<?> test) {
        return clazz != null && test != null && clazz.isAssignableFrom(test);
    }

    public static boolean isMinecraftObject(Object obj) {
        return obj != null && isMinecraftClass(obj.getClass());
    }

    public static boolean isMinecraftClass(Class<?> clazz) {
        return clazz != null && clazz.getName().startsWith(MINECRAFT);
    }

    private static boolean isOne(String type, Object obj) {
        return is(MojangValues.type(type), obj);
    }

    public static boolean isPacketClass(Object obj) {
        return isOne("net.minecraft.network.protocol.Packet", obj);
    }

    public static boolean isPacketClass(Class<?> clazz) {
        return is(MojangValues.type("net.minecraft.network.protocol.Packet"), clazz);
    }

    public static boolean isBundlePacket(Class<?> clazz) {
        return getPackedBundlePacketClass().filter(c -> c == clazz).isPresent();
    }

    public static boolean isBundleDelimiter(Class<?> clazz) {
        return getBundleDelimiterClass().filter(c -> is(c, clazz)).isPresent();
    }

    public static boolean isBlockPosition(Object obj) {
        return isOne("net.minecraft.core.BlockPos", obj);
    }

    public static boolean isChunkCoordIntPair(Object obj) {
        return isOne("net.minecraft.world.level.ChunkPos", obj);
    }

    public static boolean isMinecraftEntity(Object obj) {
        return isOne("net.minecraft.world.entity.Entity", obj);
    }

    public static boolean isMinecraftPlayer(Object obj) {
        return isOne("net.minecraft.server.level.ServerPlayer", obj);
    }

    public static boolean isItemStack(Object obj) {
        return isOne("net.minecraft.world.item.ItemStack", obj);
    }

    public static boolean isDataWatcher(Object obj) {
        return isOne("net.minecraft.network.syncher.SynchedEntityData", obj);
    }

    public static boolean isCraftPlayer(Object obj) {
        return isOne("org.bukkit.craftbukkit.entity.CraftPlayer", obj);
    }

    public static boolean isCraftItemStack(Object obj) {
        return isOne("org.bukkit.craftbukkit.inventory.CraftItemStack", obj);
    }

    public static boolean isIChatBaseComponent(Class<?> clazz) {
        return is(MojangValues.type("net.minecraft.network.chat.Component"), clazz);
    }

    /** Bukkit's stack of one of Mojang's. */
    public static ItemStack getBukkitItemStack(Object generic) {
        return generic instanceof ItemStack own ? own : generic == null ? null : NmsMode.toBukkit(generic, true);
    }

    /** Mojang's stack of one of Bukkit's. */
    public static Object getMinecraftItemStack(ItemStack specific) {
        getItemStackClass();
        return NmsMode.toMojang(specific);
    }

    /** Bukkit's entity of one of Mojang's. */
    public static Object getBukkitEntity(Object nmsObject) {
        if (nmsObject == null || nmsObject instanceof Entity) {
            return nmsObject;
        }
        try {
            return nmsObject.getClass().getMethod("getBukkitEntity").invoke(nmsObject);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot get Bukkit entity from " + nmsObject, e);
        }
    }

    public static Class<?> getAttributeBase() {
        return type("net.minecraft.world.entity.ai.attributes.Attribute");
    }

    public static Class<?> getAttributeModifierClass() {
        return type("net.minecraft.world.entity.ai.attributes.AttributeModifier");
    }

    public static Class<?> getAttributeSnapshotClass() {
        return type("net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket$AttributeSnapshot");
    }

    public static Optional<Class<?>> getBlankFormatClass() {
        return getOptionalClass("net.minecraft.network.chat.numbers.BlankFormat");
    }

    public static Class<?> getBlockClass() {
        return type("net.minecraft.world.level.block.Block");
    }

    public static Class<?> getBlockEntityInfoClass() {
        return type("net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo");
    }

    public static Class<?> getBlockEntityTypeClass() {
        return type("net.minecraft.world.level.block.entity.BlockEntityType");
    }

    public static Class<?> getBlockPositionClass() {
        return type("net.minecraft.core.BlockPos");
    }

    public static Class<?> getBuiltInRegistries() {
        return type("net.minecraft.core.registries.BuiltInRegistries");
    }

    public static Optional<Class<?>> getBundleDelimiterClass() {
        return getOptionalClass("net.minecraft.network.protocol.BundleDelimiterPacket");
    }

    public static Class<?> getByteBufClass() {
        return io.netty.buffer.ByteBuf.class;
    }

    public static Class<?> getChatDeserializer() {
        return type("net.minecraft.util.GsonHelper");
    }

    public static Class<?> getChatMutableComponentClass() {
        return type("net.minecraft.network.chat.MutableComponent");
    }

    public static Class<?> getChatSerializerClass() {
        return type("net.minecraft.network.chat.ComponentSerialization");
    }

    public static Class<?> getChunkCoordIntPair() {
        return type("net.minecraft.world.level.ChunkPos");
    }

    public static Class<?> getChunkProviderServer() {
        return type("net.minecraft.server.level.ServerChunkCache");
    }

    public static Class<?> getCodecClass() {
        return type("com.mojang.serialization.Codec");
    }

    public static Class<?> getComponentStyleClass() {
        return type("net.minecraft.network.chat.Style");
    }

    public static Class<?> getCraftChatMessage() {
        return type("org.bukkit.craftbukkit.util.CraftChatMessage");
    }

    public static Class<?> getCraftEntityClass() {
        return type("org.bukkit.craftbukkit.entity.CraftEntity");
    }

    public static Class<?> getCraftItemStackClass() {
        return type("org.bukkit.craftbukkit.inventory.CraftItemStack");
    }

    public static Class<?> getCraftMessageClass() {
        return type("org.bukkit.craftbukkit.util.CraftChatMessage");
    }

    public static Class<?> getCraftPlayerClass() {
        return type("org.bukkit.craftbukkit.entity.CraftPlayer");
    }

    public static Class<?> getCraftServer() {
        return type("org.bukkit.craftbukkit.CraftServer");
    }

    public static Class<?> getCraftSoundClass() {
        return type("org.bukkit.craftbukkit.CraftSound");
    }

    public static Class<?> getCraftWorldClass() {
        return type("org.bukkit.craftbukkit.CraftWorld");
    }

    public static Class<?> getDamageTypeClass() {
        return type("net.minecraft.world.damagesource.DamageType");
    }

    public static Class<?> getDataWatcherClass() {
        return type("net.minecraft.network.syncher.SynchedEntityData");
    }

    public static Class<?> getDataWatcherItemClass() {
        return type("net.minecraft.network.syncher.SynchedEntityData$DataItem");
    }

    public static Class<?> getDataWatcherObjectClass() {
        return type("net.minecraft.network.syncher.EntityDataAccessor");
    }

    public static Class<?> getDataWatcherRegistryClass() {
        return type("net.minecraft.network.syncher.EntityDataSerializers");
    }

    public static Class<?> getDataWatcherSerializerClass() {
        return type("net.minecraft.network.syncher.EntityDataSerializer");
    }

    public static Class<?> getDimensionManager() {
        return type("net.minecraft.world.level.dimension.DimensionType");
    }

    public static Class<?> getDynamicOpsClass() {
        return type("com.mojang.serialization.DynamicOps");
    }

    public static Class<?> getEntityClass() {
        return type("net.minecraft.world.entity.Entity");
    }

    public static Class<?> getEntityHumanClass() {
        return type("net.minecraft.world.entity.player.Player");
    }

    public static Class<?> getEntityPlayerClass() {
        return type("net.minecraft.server.level.ServerPlayer");
    }

    public static Class<?> getEntityTrackerClass() {
        return type("net.minecraft.server.level.ChunkMap$TrackedEntity");
    }

    public static Class<?> getEntityTypes() {
        return type("net.minecraft.world.entity.EntityType");
    }

    public static Class<?> getEnumEntityUseActionClass() {
        return type("net.minecraft.world.InteractionHand");
    }

    public static Class<?> getEnumProtocolClass() {
        return type("net.minecraft.network.ConnectionProtocol");
    }

    public static Optional<Class<?>> getFixedFormatClass() {
        return getOptionalClass("net.minecraft.network.chat.numbers.FixedFormat");
    }

    public static Class<?> getFluidTypeClass() {
        return type("net.minecraft.world.level.material.Fluid");
    }

    public static Class<?> getGameProfileClass() {
        return type("com.mojang.authlib.GameProfile");
    }

    public static Class<?> getGameProfilePropertyMapClass() {
        return type("com.mojang.authlib.properties.PropertyMap");
    }

    public static Class<?> getGameStateClass() {
        return type("net.minecraft.network.protocol.game.ClientboundGameEventPacket$Type");
    }

    public static Class<?> getHolderClass() {
        return type("net.minecraft.core.Holder");
    }

    public static Class<?> getHolderGetterProviderClass() {
        return type("net.minecraft.core.HolderGetter$Provider");
    }

    public static Class<?> getHolderLookupProviderClass() {
        return type("net.minecraft.core.HolderLookup$Provider");
    }

    public static Class<?> getIBlockDataClass() {
        return type("net.minecraft.world.level.block.state.BlockState");
    }

    public static Class<?> getIChatBaseComponentArrayClass() {
        return getArrayClass(getIChatBaseComponentClass());
    }

    public static Class<?> getIChatBaseComponentClass() {
        return type("net.minecraft.network.chat.Component");
    }

    public static Class<?> getIRegistry() {
        return type("net.minecraft.core.Registry");
    }

    public static Class<?> getInt2ObjectMapClass() {
        return type("it.unimi.dsi.fastutil.ints.Int2ObjectMap");
    }

    public static Class<?> getIntArrayListClass() {
        return type("it.unimi.dsi.fastutil.ints.IntArrayList");
    }

    public static Class<?> getItemClass() {
        return type("net.minecraft.world.item.Item");
    }

    public static Class<?> getItemStackArrayClass() {
        return getArrayClass(getItemStackClass());
    }

    public static Class<?> getItemStackClass() {
        return type("net.minecraft.world.item.ItemStack");
    }

    public static Class<?> getJsonOpsClass() {
        return type("com.mojang.serialization.JsonOps");
    }

    public static Class<?> getLevelChunkPacketDataClass() {
        return type("net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData");
    }

    public static Class<?> getLightUpdatePacketDataClass() {
        return type("net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData");
    }

    public static Class<?> getMerchantRecipeList() {
        return type("net.minecraft.world.item.trading.MerchantOffers");
    }

    public static Class<?> getMessageSignatureClass() {
        return type("net.minecraft.network.chat.MessageSignature");
    }

    public static Class<?> getMinecraftGsonClass() {
        return com.google.gson.Gson.class;
    }

    public static Class<?> getMinecraftKeyClass() {
        return type("net.minecraft.resources.Identifier");
    }

    public static Class<?> getMinecraftServerClass() {
        return type("net.minecraft.server.MinecraftServer");
    }

    public static Class<?> getMobEffectClass() {
        return type("net.minecraft.world.effect.MobEffect");
    }

    public static Class<?> getMobEffectListClass() {
        return type("net.minecraft.world.effect.MobEffect");
    }

    public static Class<?> getNBTBaseClass() {
        return type("net.minecraft.nbt.Tag");
    }

    public static Class<?> getNBTCompoundClass() {
        return type("net.minecraft.nbt.CompoundTag");
    }

    public static Class<?> getNBTReadLimiterClass() {
        return type("net.minecraft.nbt.NbtAccounter");
    }

    public static Class<?> getNbtCompressedStreamToolsClass() {
        return type("net.minecraft.nbt.NbtIo");
    }

    public static Class<?> getNbtOpsClass() {
        return type("net.minecraft.nbt.NbtOps");
    }

    public static Class<?> getNbtTagTypes() {
        return type("net.minecraft.nbt.TagTypes");
    }

    public static Class<?> getNetworkManagerClass() {
        return type("net.minecraft.network.Connection");
    }

    public static Class<?> getNmsWorldClass() {
        return type("net.minecraft.world.level.Level");
    }

    public static Class<?> getNonNullListClass() {
        return type("net.minecraft.core.NonNullList");
    }

    public static Optional<Class<?>> getNumberFormatClass() {
        return getOptionalClass("net.minecraft.network.chat.numbers.NumberFormat");
    }

    public static Optional<Class<?>> getPackedBundlePacketClass() {
        return getOptionalClass("net.minecraft.network.protocol.game.ClientboundBundlePacket");
    }

    public static Class<?> getPacketClass() {
        return type("net.minecraft.network.protocol.Packet");
    }

    public static Class<?> getPacketDataSerializerClass() {
        return type("net.minecraft.network.FriendlyByteBuf");
    }

    public static Class<?> getPacketFlowClass() {
        return type("net.minecraft.network.protocol.PacketFlow");
    }

    public static Class<?> getParticleParam() {
        return type("net.minecraft.core.particles.ParticleOptions");
    }

    public static Class<?> getParticleTypeClass() {
        return type("net.minecraft.core.particles.ParticleType");
    }

    public static Class<?> getPlayerChunkMap() {
        return type("net.minecraft.server.level.ChunkMap");
    }

    public static Class<?> getPlayerConnectionClass() {
        return type("net.minecraft.server.network.ServerGamePacketListenerImpl");
    }

    public static Class<?> getPlayerInfoDataClass() {
        return type("net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket$Entry");
    }

    public static Class<?> getPlayerListClass() {
        return type("net.minecraft.server.players.PlayerList");
    }

    public static Class<?> getPositionMoveRotationClass() {
        return type("net.minecraft.world.entity.PositionMoveRotation");
    }

    public static Optional<Class<?>> getPositionPathClass() {
        return getOptionalClass("net.minecraft.world.entity.PositionPath");
    }

    public static Class<?> getProfilePublicKeyClass() {
        return type("net.minecraft.world.entity.player.ProfilePublicKey");
    }

    public static Class<?> getProfilePublicKeyDataClass() {
        return type("net.minecraft.world.entity.player.ProfilePublicKey$Data");
    }

    public static Class<?> getProtocolInfoClass() {
        return type("net.minecraft.network.ProtocolInfo");
    }

    public static Class<?> getRegistryAccessClass() {
        return type("net.minecraft.core.RegistryAccess");
    }

    public static Optional<Class<?>> getRegistryFriendlyByteBufClass() {
        return getOptionalClass("net.minecraft.network.RegistryFriendlyByteBuf");
    }

    public static Class<?> getRemoteChatSessionClass() {
        return type("net.minecraft.network.chat.RemoteChatSession");
    }

    public static Class<?> getRemoteChatSessionDataClass() {
        return type("net.minecraft.network.chat.RemoteChatSession$Data");
    }

    public static Class<?> getResourceKey() {
        return type("net.minecraft.resources.ResourceKey");
    }

    public static Class<?> getSectionPosition() {
        return type("net.minecraft.core.SectionPos");
    }

    public static Class<?> getSectionPositionClass() {
        return type("net.minecraft.core.SectionPos");
    }

    public static Class<?> getServerConnectionClass() {
        return type("net.minecraft.server.network.ServerConnectionListener");
    }

    public static Class<?> getServerPingClass() {
        return type("net.minecraft.network.protocol.status.ServerStatus");
    }

    public static Class<?> getServerPingPlayerSampleClass() {
        return type("net.minecraft.network.protocol.status.ServerStatus$Players");
    }

    public static Class<?> getServerPingServerDataClass() {
        return type("net.minecraft.network.protocol.status.ServerStatus$Version");
    }

    public static Class<?> getSoundEffectClass() {
        return type("net.minecraft.sounds.SoundEvent");
    }

    public static Class<?> getStatisticClass() {
        return type("net.minecraft.stats.Stat");
    }

    public static Class<?> getStatisticListClass() {
        return type("net.minecraft.stats.Stats");
    }

    public static Class<?> getStreamCodecClass() {
        return type("net.minecraft.network.codec.StreamCodec");
    }

    public static Class<?> getStyleSerializerClass() {
        return type("net.minecraft.network.chat.Style$Serializer");
    }

    public static Optional<Class<?>> getStyledFormatClass() {
        return getOptionalClass("net.minecraft.network.chat.numbers.StyledFormat");
    }

    public static Optional<Class<?>> getTeamColorClass() {
        return getOptionalClass("net.minecraft.world.scores.TeamColor");
    }

    public static Optional<Class<?>> getTeamParametersClass() {
        return getOptionalClass("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket$Parameters");
    }

    public static Class<?> getTileEntityClass() {
        return type("net.minecraft.world.level.block.entity.BlockEntity");
    }

    public static Class<?> getVec3DClass() {
        return type("net.minecraft.world.phys.Vec3");
    }

    public static Optional<Class<?>> getVecDeltaClass() {
        return getOptionalClass("net.minecraft.network.protocol.game.VecDelta");
    }

    public static Class<?> getWorldServerClass() {
        return type("net.minecraft.server.level.ServerLevel");
    }
}
