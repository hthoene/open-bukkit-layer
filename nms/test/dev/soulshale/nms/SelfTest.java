// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.nms;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * Offline test of NMS mode without a server: bootstrap, registries, a player mirror, packets
 * through Mojang's pipeline (what holograms and NPC plugins do), items as SNBT, Paper's
 * additions. Prints the memory and time it took. Run by {@code boot.TestLaunch}.
 */
public final class SelfTest {
    private SelfTest() {}

    static final Map<UUID, List<byte[]>> SENT = new ConcurrentHashMap<>();
    /** Serverbound bodies the tap gave Soulshale for a connection. */
    static final List<byte[]> RECEIVED = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Throwable {
        long t0 = System.nanoTime();
        System.gc();
        long heap0 = used();
        Nms.bootstrap(new FakeHost());
        long t1 = System.nanoTime();
        Path packs = Files.createTempDirectory("nms-selftest");
        List<String> diff = Nms.start(packs.resolve("datapacks"), List.of("vanilla"));
        check(diff.isEmpty(), "registries consistent: " + diff);
        long t2 = System.nanoTime();
        System.gc();
        long heap1 = used();
        System.out.printf("bootstrap %d ms, data registries + shadow server %d ms, heap +%d MiB, classes %d%n",
                (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (heap1 - heap0) >> 20,
                ManagementFactory.getClassLoadingMXBean().getLoadedClassCount());

        UUID uuid = UUID.randomUUID();
        ServerPlayer player = Nms.player(uuid);
        check(player != null && player.getId() == 42, "player mirror with Soulshale's id");
        check(player.level() instanceof ServerLevel && player.getX() == 1.5, "mirror position");
        check(Nms.server().getPlayerList().getPlayer(uuid) == player, "player list");

        // What hologram plugins do: packet-only entities.
        ServerLevel level = player.level();
        Display.TextDisplay text = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
        text.setPos(1, 70, 1);
        check(text.getId() >= 1_000_000, "reserved entity id " + text.getId());
        ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, level);
        stand.setCustomName(Component.literal("Hologram"));
        stand.setCustomNameVisible(true);
        stand.setInvisible(true);
        var add = new ClientboundAddEntityPacket(stand.getId(), stand.getUUID(), 1, 70, 1, 0, 0, EntityTypes.ARMOR_STAND, 0,
                Vec3.ZERO, 0);
        var data = new ClientboundSetEntityDataPacket(stand.getId(), stand.getEntityData().packDirty());
        player.connection.send(new ClientboundBundlePacket(List.of(add, data)));
        // What NPC plugins do: a ServerPlayer that never joins.
        ServerPlayer npc = new ServerPlayer(Nms.server(), level,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "NPC"), ClientInformation.createDefault());
        npc.setPos(3, 70, 3);
        // Paper's constructor (EnumSet, Entry), added in memory.
        ClientboundPlayerInfoUpdatePacket info = ClientboundPlayerInfoUpdatePacket.class
                .getConstructor(EnumSet.class, ClientboundPlayerInfoUpdatePacket.Entry.class)
                .newInstance(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER),
                        new ClientboundPlayerInfoUpdatePacket.Entry(npc.getUUID(), npc.getGameProfile(), true, 0,
                                net.minecraft.world.level.GameType.SURVIVAL, null, true, 0, null));
        check(info.entries().size() == 1, "Paper's ClientboundPlayerInfoUpdatePacket(EnumSet, Entry)");
        player.connection.send(info);
        for (int i = 0; i < 100 && SENT.getOrDefault(uuid, List.of()).size() < 5; i++) {
            Thread.sleep(10);
        }
        List<byte[]> sent = SENT.getOrDefault(uuid, List.of());
        List<Integer> ids = new ArrayList<>();
        for (byte[] b : sent) {
            ids.add(b[0] & 0x7f);
        }
        // bundle delimiter, add entity, entity data, delimiter, player info
        check(sent.size() == 5, "5 packets on the player's connection, got " + ids);
        check(ids.get(0).equals(ids.get(3)), "bundle delimiters " + ids);

        ItemStack sword = Values.item("{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:enchantments\":{\"minecraft:sharpness\":5}}}");
        check(sword.getCount() == 1 && sword.isEnchanted(), "item from SNBT");
        String snbt = Values.snbt(sword);
        check(snbt.contains("sharpness"), "item to SNBT " + snbt);
        Component c = Values.text("{\"text\":\"hi\",\"color\":\"red\"}");
        check(c.getString().equals("hi") && Values.toJson(c).contains("red"), "text JSON");

        check(java.lang.reflect.Modifier.isPublic(net.minecraft.world.entity.player.Player.class.getDeclaredField("gameProfile").getModifiers()),
                "Paper's public Player.gameProfile");
        // Iris finds these by their exact modifiers (protected int, private final List, protected final Either).
        int height = net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece.class.getDeclaredField("heightPosition").getModifiers();
        int children = net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces.MonumentBuilding.class
                .getDeclaredField("childPieces").getModifiers();
        int template = net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement.class.getDeclaredField("template").getModifiers();
        check(java.lang.reflect.Modifier.isProtected(height) && !java.lang.reflect.Modifier.isFinal(height)
                && java.lang.reflect.Modifier.isPrivate(children) && java.lang.reflect.Modifier.isFinal(children)
                && java.lang.reflect.Modifier.isProtected(template) && java.lang.reflect.Modifier.isFinal(template),
                "structure piece fields keep Vanilla's access (Iris)");
        check(net.minecraft.server.MinecraftServer.class.getMethod("getServer") != null, "Paper's MinecraftServer.getServer()");
        var team = new net.minecraft.world.scores.PlayerTeam(new net.minecraft.world.scores.Scoreboard(), "t");
        Object teamPacket = net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.class
                .getMethod("createMultiplePlayerPacket", net.minecraft.world.scores.PlayerTeam.class, java.util.Collection.class,
                        net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Action.class)
                .invoke(null, team, List.of("a", "b"), net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Action.ADD);
        check(((net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket) teamPacket).getPlayers().size() == 2,
                "Paper's ClientboundSetPlayerTeamPacket.createMultiplePlayerPacket");
        // Method handles: reflection would resolve every method's types, also getBukkitEntity()'s CraftBukkit ones.
        var lookup = java.lang.invoke.MethodHandles.publicLookup();
        var type = java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.InteractionHand.class, boolean.class);
        lookup.findVirtual(net.minecraft.world.entity.LivingEntity.class, "startUsingItem", type)
                .invoke(stand, net.minecraft.world.InteractionHand.MAIN_HAND, true);
        check(true, "Paper's LivingEntity.startUsingItem(hand, force)");
        var wolf = new net.minecraft.world.entity.animal.wolf.Wolf(EntityTypes.WOLF, level);
        lookup.findVirtual(net.minecraft.world.entity.TamableAnimal.class, "setInSittingPose",
                java.lang.invoke.MethodType.methodType(void.class, boolean.class, boolean.class)).invoke(wolf, true, false);
        check(wolf.isInSittingPose(), "Paper's TamableAnimal.setInSittingPose(sitting, event)");
        Object tracker = net.minecraft.server.level.ServerEntity.class.getConstructor(ServerLevel.class,
                net.minecraft.world.entity.Entity.class, net.minecraft.world.entity.UpdateInterval.class, boolean.class,
                net.minecraft.server.level.ServerEntity.Synchronizer.class, java.util.Set.class)
                .newInstance(level, text, net.minecraft.world.entity.UpdateInterval.NEVER, false, null, java.util.Set.of());
        check(tracker != null, "Paper's ServerEntity(..., Set)");
        npc.getClass().getField("listName").set(npc, Component.literal("npc"));
        check(true, "Paper's ServerPlayer.listName");
        ArmorStand seat = new ArmorStand(EntityTypes.ARMOR_STAND, level);
        check(player.startRiding(seat, true, true) && player.getVehicle() == seat, "player mounts a packet-only seat (sit plugins)");
        player.stopRiding();
        check(!level.noCollision(new net.minecraft.world.phys.AABB(0.2, 64.2, 0.2, 0.8, 64.8, 0.8)),
                "collision checks read Soulshale's blocks (sit plugins)");
        check(level.getWaypointManager() != null, "the shadow level has a waypoint manager (sit plugins)");
        check(Nms.server().getWorldData().enabledFeatures().contains(net.minecraft.world.flag.FeatureFlags.VANILLA),
                "MinecraftServer.getWorldData() (Worlds)");
        check(((net.minecraft.world.level.entity.LevelEntityGetter<?>) ServerLevel.class.getMethod("getEntities").invoke(level))
                .get(42) == player, "ServerLevel.getEntities() finds the mirrors (InteractionVisualizer)");
        var dimensions = Nms.server().getWorldGenSettings().dimensions().dimensions();
        check(level.getSeed() == Nms.host().seed("minecraft:overworld")
                && dimensions.get(net.minecraft.world.level.dimension.LevelStem.OVERWORLD).generator()
                        == level.getChunkSource().getGenerator()
                && dimensions.containsKey(net.minecraft.world.level.dimension.LevelStem.NETHER),
                "ServerLevel.getSeed and the dimensions of the world gen settings (Pl3xMap)");
        check(level.getWorldBorder() == level.getWorldBorder(), "one world border object per level (Pl3xMap reads it per block)");
        check(Nms.server().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().endsWith("selftest-world"),
                "MinecraftServer.getWorldPath (Voxy)");
        var chunks = ServerLevel.class.getMethod("getChunkIfLoaded", int.class, int.class);
        check(chunks.invoke(level, 0, 0) instanceof net.minecraft.world.level.chunk.LevelChunk chunk && chunk.getBlockEntities().isEmpty()
                && chunks.invoke(level, 5, 5) == null, "Paper's ServerLevel.getChunkIfLoaded (InteractionVisualizer)");
        Object relit = level.getChunkSource().getLightEngine().getClass().getMethod("starlight$serverRelightChunks",
                java.util.Collection.class, java.util.function.Consumer.class, java.util.function.IntConsumer.class)
                .invoke(level.getChunkSource().getLightEngine(), List.of(), null, null);
        check(Integer.valueOf(0).equals(relit), "Paper's starlight$serverRelightChunks (Axiom)");
        Object tickData = net.minecraft.server.MinecraftServer.class.getField("tickTimes5s").get(Nms.server());
        check(tickData != null && Nms.server().tickRateManager().nanosecondsPerTick() > 0, "Paper's tick times (TabTPS)");
        Object ingredient = net.minecraft.world.item.crafting.Ingredient.class.getMethod("ofStacks", List.class)
                .invoke(null, List.of(new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
        check(((net.minecraft.world.item.crafting.Ingredient) ingredient).test(new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD))
                && PaperBridge.stacks((net.minecraft.world.item.crafting.Ingredient) ingredient).size() == 1,
                "Paper's Ingredient.ofStacks (CustomCrafting)");
        var attributes = (java.util.Map<?, ?>) Fields.get(player.getAttributes(),
                net.minecraft.world.entity.ai.attributes.AttributeMap.class, "attributes");
        check(attributes.getClass().getSimpleName().equals("WatchedAttributes"), "attribute map of a mirror is watched (MythicMobs)");
        channelListeners();
        objectHandlers();
        System.gc();
        System.out.printf("NMS self test passed; heap now +%d MiB, classes %d%n", (used() - heap0) >> 20,
                ManagementFactory.getClassLoadingMXBean().getLoadedClassCount());
        Nms.quit(uuid);
        System.exit(0);
    }

    /**
     * Paper's channel listeners (ViaVersion's way in): a registered one starts the tap, its
     * handlers get the connection's packets, and a handshake they give another protocol version
     * keeps the client's.
     */
    private static void channelListeners() {
        List<String> seen = new CopyOnWriteArrayList<>();
        net.kyori.adventure.key.Key key = net.kyori.adventure.key.Key.key("selftest", "injector");
        io.papermc.paper.network.ChannelInitializeListenerHolder.addListener(key, channel -> {
            if (((java.net.InetSocketAddress) channel.remoteAddress()).getPort() == 5002) {
                // translates as ViaVersion does: the fed buffer is released, a new one goes on
                channel.pipeline().addBefore("decoder", "selftest-copy",
                        new io.netty.handler.codec.MessageToMessageDecoder<io.netty.buffer.ByteBuf>() {
                            @Override
                            protected void decode(io.netty.channel.ChannelHandlerContext ctx, io.netty.buffer.ByteBuf msg,
                                    List<Object> out) {
                                out.add(io.netty.buffer.Unpooled.copiedBuffer(msg));
                            }
                        });
            }
            channel.pipeline().addBefore("decoder", "selftest-decoder", new io.netty.channel.ChannelInboundHandlerAdapter() {
                @Override
                public void channelRead(io.netty.channel.ChannelHandlerContext ctx, Object msg) {
                    io.netty.buffer.ByteBuf buf = (io.netty.buffer.ByteBuf) msg;
                    seen.add(ctx.channel().remoteAddress() + " " + Taps.protocol(io.netty.buffer.ByteBufUtil.getBytes(buf)));
                    if (((java.net.InetSocketAddress) ctx.channel().remoteAddress()).getPort() == 5001) {
                        buf.setByte(buf.readerIndex() + 1, 5);
                    }
                    ctx.fireChannelRead(msg);
                }
            });
        });
        Taps.check();
        // id 0, protocol 128, address "", port 25565, intent login
        byte[] handshake = {0, (byte) 0x80, 0x01, 0, 0x63, (byte) 0xdd, 2};
        check(Taps.packet(Taps.SERVERBOUND, Taps.HANDSHAKE, 7, null, "127.0.0.1:5000", handshake, null) == null
                && seen.equals(List.of("/127.0.0.1:5000 128")), "Paper's ChannelInitializeListener sees the handshake " + seen);
        check(Taps.packet(Taps.SERVERBOUND, Taps.HANDSHAKE, 8, null, "127.0.0.1:5001", handshake.clone(), null) == null
                && seen.size() == 2, "a handshake keeps the client's protocol version " + seen);
        check(Taps.packet(Taps.SERVERBOUND, Taps.HANDSHAKE, 9, null, "127.0.0.1:5002", handshake.clone(), null) == null
                && seen.size() == 3, "a handler that passes a new buffer on keeps the packet " + seen);
        io.papermc.paper.network.ChannelInitializeListenerHolder.removeListener(key);
    }

    /**
     * Handlers that work on Mojang's packet objects (ProtocolLib-style injectors, TAB, chat
     * rewriters) find the channel registered when Paper's listeners run, see the packets as
     * objects before {@code packet_handler}, and drop, keep or replace them.
     */
    private static void objectHandlers() {
        List<String> seen = new CopyOnWriteArrayList<>();
        net.kyori.adventure.key.Key key = net.kyori.adventure.key.Key.key("selftest", "objects");
        io.papermc.paper.network.ChannelInitializeListenerHolder.addListener(key, channel -> {
            seen.add("registered=" + channel.isRegistered() + " loop=" + (channel.eventLoop() != null));
            channel.pipeline().addBefore(TapChannel.PACKET_HANDLER, "selftest-objects", new io.netty.channel.ChannelDuplexHandler() {
                @Override
                public void channelRead(io.netty.channel.ChannelHandlerContext ctx, Object msg) {
                    seen.add("in " + msg.getClass().getSimpleName());
                    if (msg instanceof net.minecraft.network.protocol.game.ServerboundChatCommandPacket p) {
                        if (p.command().equals("drop")) {
                            return;
                        }
                        if (p.command().equals("swap")) {
                            msg = new net.minecraft.network.protocol.game.ServerboundChatCommandPacket("swapped");
                        }
                    }
                    ctx.fireChannelRead(msg);
                }

                @Override
                public void write(io.netty.channel.ChannelHandlerContext ctx, Object msg, io.netty.channel.ChannelPromise promise) {
                    seen.add("out " + msg.getClass().getSimpleName());
                    if (msg instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket p) {
                        if (p.content().getString().equals("drop")) {
                            promise.setSuccess();
                            return;
                        }
                        if (p.content().getString().equals("swap")) {
                            msg = new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("swapped"), false);
                        }
                    }
                    ctx.write(msg, promise);
                }
            });
            // After packet_handler, as FreedomChat's: the connection writes from the tail.
            channel.pipeline().addAfter(TapChannel.PACKET_HANDLER, "selftest-after", new io.netty.channel.ChannelOutboundHandlerAdapter() {
                @Override
                public void write(io.netty.channel.ChannelHandlerContext ctx, Object msg, io.netty.channel.ChannelPromise promise) {
                    seen.add("after " + msg.getClass().getSimpleName());
                    ctx.write(msg, promise);
                }
            });
        });
        Taps.check();
        byte[] handshake = {0, (byte) 0x80, 0x01, 0, 0x63, (byte) 0xdd, 2};
        check(Taps.packet(Taps.SERVERBOUND, Taps.HANDSHAKE, 20, null, "127.0.0.1:5010", handshake, null) == null
                && seen.get(0).equals("registered=true loop=true") && seen.contains("in ClientIntentionPacket"),
                "Paper's listeners find the channel on its loop; handlers before packet_handler see the handshake " + seen);
        byte[] keep = Nms.encode(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket("keep"));
        check(Taps.packet(Taps.SERVERBOUND, Taps.PLAY, 20, null, null, keep, null) == null, "a serverbound packet object passed on unchanged");
        check(Taps.packet(Taps.SERVERBOUND, Taps.PLAY, 20, null, null,
                Nms.encode(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket("drop")), null) == Taps.CANCEL,
                "a serverbound packet object dropped");
        RECEIVED.clear();
        check(Taps.packet(Taps.SERVERBOUND, Taps.PLAY, 20, null, null,
                Nms.encode(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket("swap")), null) == Taps.CANCEL
                && RECEIVED.size() == 1 && java.util.Arrays.equals(RECEIVED.get(0),
                        Nms.encode(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket("swapped"))),
                "a serverbound packet object replaced");
        // A player in play: what plugins write while a packet passes goes around it.
        UUID tester = UUID.randomUUID();
        Taps.packet(Taps.SERVERBOUND, Taps.PLAY, 20, tester, null, keep, null);
        List<byte[]> around = new CopyOnWriteArrayList<>();
        Taps.Around a = (after, body) -> around.add(body);
        byte[] hello = Nms.encode(new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("hello"), false));
        check(Taps.packet(Taps.CLIENTBOUND, Taps.PLAY, 20, tester, null, hello, a) == null && seen.contains("out ClientboundSystemChatPacket")
                && seen.contains("after ClientboundSystemChatPacket"),
                "handlers above the encoder see a clientbound packet object " + seen);
        check(Taps.packet(Taps.CLIENTBOUND, Taps.PLAY, 20, tester, null,
                Nms.encode(new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("drop"), false)), a)
                == Taps.CANCEL && around.isEmpty(), "a clientbound packet object dropped");
        check(Taps.packet(Taps.CLIENTBOUND, Taps.PLAY, 20, tester, null,
                Nms.encode(new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("swap"), false)), a)
                == Taps.CANCEL && around.size() == 1 && java.util.Arrays.equals(around.get(0),
                        Nms.encode(new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(Component.literal("swapped"), false))),
                "a clientbound packet object replaced in its place");
        // finish_configuration passes Mojang's encoder, which then waits for the next protocol.
        Taps.packet(Taps.SERVERBOUND, Taps.HANDSHAKE, 21, null, "127.0.0.1:5011", handshake.clone(), null);
        Taps.packet(Taps.CLIENTBOUND, Taps.CONFIGURATION, 21, null, null, encodeConfiguration(
                net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket.INSTANCE), null);
        UUID other = UUID.randomUUID();
        Taps.packet(Taps.SERVERBOUND, Taps.PLAY, 21, other, null, keep, null);
        check(Taps.packet(Taps.CLIENTBOUND, Taps.PLAY, 21, other, null, hello, a) == null
                && Taps.channel(other).pipeline().get("encoder") instanceof net.minecraft.network.PacketEncoder<?>
                && Taps.channel(other).pipeline().get("unbundler") != null,
                "the encoder and bundle unpacker are back after finish_configuration");
        io.papermc.paper.network.ChannelInitializeListenerHolder.removeListener(key);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static byte[] encodeConfiguration(net.minecraft.network.protocol.Packet<?> packet) {
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        ((net.minecraft.network.codec.StreamCodec) net.minecraft.network.protocol.configuration.ConfigurationProtocols.CLIENTBOUND.codec())
                .encode(buf, packet);
        return io.netty.buffer.ByteBufUtil.getBytes(buf);
    }

    private static long used() {
        Runtime r = Runtime.getRuntime();
        return r.totalMemory() - r.freeMemory();
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok " + what);
    }

    /** A host with three worlds and one player at (1.5, 70, 1.5); records sent packets. */
    static final class FakeHost implements NmsHost {
        private int nextId = 1_000_000;

        @Override
        public void log(int level, String message) {
            System.out.println("[NMS] " + message);
        }

        @Override
        public boolean isServerThread() {
            return true;
        }

        @Override
        public synchronized int reserveEntityIds(int count) {
            int first = nextId;
            nextId += count;
            return first;
        }

        @Override
        public Path levelDirectory() {
            return Path.of("selftest-world");
        }

        @Override
        public int[] blockEntities(String dimension, int chunkX, int chunkZ) {
            return chunkX == 0 && chunkZ == 0 ? new int[0] : null;
        }

        @Override
        public void sendPacket(UUID player, byte[] body) {
            SENT.computeIfAbsent(player, k -> new CopyOnWriteArrayList<>()).add(body);
        }

        @Override
        public void kick(UUID player, String reasonJson) {}

        @Override
        public boolean receiveConnection(long connection, byte[] body) {
            RECEIVED.add(body);
            return true;
        }

        @Override
        public boolean packetTap(boolean on) {
            return true;
        }

        @Override
        public List<World> worlds() {
            return List.of(new World("minecraft:overworld", "minecraft:overworld"),
                    new World("minecraft:the_nether", "minecraft:the_nether"));
        }

        @Override
        public Player player(UUID uuid) {
            return new Player(uuid, "Tester", 42, "minecraft:overworld", 1.5, 70, 1.5, 0, 0, 0, 20, null, null);
        }

        @Override
        public List<UUID> onlinePlayers() {
            return List.of();
        }

        @Override
        public int blockState(String dimension, int x, int y, int z) {
            return 1;
        }

        @Override
        public void setBlockState(String dimension, int x, int y, int z, int state) {}

        @Override
        public long[] time(String dimension) {
            return new long[] {0, 0};
        }

        @Override
        public int difficulty(String dimension) {
            return 2;
        }

        @Override
        public int opLevel(UUID player) {
            return 0;
        }

        @Override
        public int tickCount() {
            return 0;
        }

        @Override
        public int maxPlayers() {
            return 20;
        }

        @Override
        public List<String> registryEntries(String registry) {
            return null;
        }

        @Override
        public String blockStateName(int id) {
            return id < Block.BLOCK_STATE_REGISTRY.size()
                    ? net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(Block.stateById(id)) : null;
        }

        @Override
        public int seaLevel(String dimension) {
            return 63;
        }

        @Override
        public java.util.List<java.util.UUID> viewers(String dimension, java.util.UUID entity) {
            return java.util.List.of();
        }

        @Override
        public Object bukkitEntity(Object entity) {
            return null;
        }

        @Override
        public Object bukkitWorld(String dimension) {
            return null;
        }

        @Override
        public Object bukkitServer() {
            return null;
        }
    }
}
