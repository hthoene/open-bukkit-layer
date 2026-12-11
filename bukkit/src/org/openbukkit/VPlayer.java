// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.permissions.PermissibleBase;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/** An online player as a Bukkit {@link Player}. Permissions go through its {@code perm} permissible. */
public abstract class VPlayer extends org.bukkit.craftbukkit.entity.CraftPlayer
        implements Player,
                VPlayerClient,
                VPlayerFakes,
                VPlayerMore,
                VPlayerViews,
                VPlayerDialogs,
                VPlayerBorders,
                VPlayerGaps {
    static final MethodHandle NEW = Impl.constructor(VPlayer.class, VWorld.class, UUID.class, String.class);

    private volatile String name;
    /** The profile a plugin gave the player ({@code setPlayerProfile}), null for its own. */
    private volatile com.destroystokyo.paper.profile.PlayerProfile profile;

    private String displayName;
    private Component displayComponent;
    private String listName;
    private PlayerTeleportEvent.TeleportCause teleportCause;
    private final long joined = System.currentTimeMillis();
    /** The player's own view and simulation distance as last read (index 0, 1); MIN_VALUE before the first read. */
    final int[] lastDistances = {Integer.MIN_VALUE, Integer.MIN_VALUE};

    /**
     * Reads the player's own view and simulation distance at its join: a network thread asking
     * before any other read gets these ({@link VEntityTraits#distance}).
     */
    void readDistances() {
        if (VEntityTraits.on()) {
            try {
                getViewDistance();
                getSimulationDistance();
            } catch (RuntimeException e) {
                // not readable here; the next read on a world thread keeps them
            }
        }
    }

    @SuppressWarnings("this-escape")
    protected VPlayer(VWorld world, UUID uuid, String name) {
        super(world, uuid);
        this.name = name;
        this.perm = new PermissibleBase(this);
    }

    static VPlayer create(VWorld world, UUID uuid, String name) {
        try {
            return (VPlayer) NEW.invokeExact(world, uuid, name);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    protected int worldId() {
        // Callers evaluate this between their own scratch allocations: keep those.
        var s = Native.scratchKept();
        MemorySegment out = s.alloc(SoulPlayers.PlayerInfo.SIZE);
        out.set(JAVA_INT, SoulPlayers.PlayerInfo.size, (int) SoulPlayers.PlayerInfo.SIZE);
        if (SoulPlayers.info(Native.plugin, s.uuid(uuid), out) == SoulCore.status.OK) {
            int id = EntityApi.worldIndex(out, SoulPlayers.PlayerInfo.world);
            if (world == null || id != world.id) {
                VWorld w = Layer.server.world(id);
                if (w != null) {
                    world = w;
                }
            }
        }
        return world == null ? 0 : world.id;
    }

    @Override
    public org.bukkit.World getWorld() {
        if (teleportedTo != null) {
            Location to = pendingTeleport();
            if (to != null) {
                return to.getWorld();
            }
        }
        worldId();
        return world;
    }

    /** NMS mode: the player's last mirror ({@code CraftPlayer.getHandle()}), kept after quit. */
    volatile Object nmsHandle;

    @Override
    public com.destroystokyo.paper.profile.PlayerProfile getPlayerProfile() {
        com.destroystokyo.paper.profile.PlayerProfile own = profile;
        return own != null ? own.clone() : VProfile.create(getUniqueId(), getName());
    }

    /**
     * Paper's: the player's name and properties (its skin in {@code textures}) change for this
     * session; everyone gets its tab list entry again and sees it anew, the player itself too
     * ({@link #refresh}). The UUID stays.
     */
    @Override
    public void setPlayerProfile(com.destroystokyo.paper.profile.PlayerProfile profile) {
        applyProfile(profile, true);
    }

    /**
     * {@link #setPlayerProfile}; with {@code refresh} the player's own client also sees it anew
     * (without: a plugin that changed the profile of the player's mirror respawns it itself).
     */
    public void applyProfile(com.destroystokyo.paper.profile.PlayerProfile profile, boolean refresh) {
        VEntityKinds.notNull(profile, "Profile");
        com.google.gson.JsonArray properties = new com.google.gson.JsonArray();
        for (com.destroystokyo.paper.profile.ProfileProperty p : profile.getProperties()) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("name", p.getName());
            o.addProperty("value", p.getValue());
            if (p.getSignature() != null) {
                o.addProperty("signature", p.getSignature());
            }
            properties.add(o);
        }
        String newName = profile.getName() != null ? profile.getName() : name;
        var s = Native.scratch();
        Ctx.check(
                SoulPlayers.set_profile(Ctx.current(), s.uuid(uuid), s.str(newName), s.str(properties.toString())),
                "Player.setPlayerProfile");
        this.name = newName;
        this.profile = profile.clone();
        if (refresh) {
            refresh(true);
        }
    }

    /**
     * Paper's {@code CraftPlayer.refreshPlayer}: the player's own client sees the player anew,
     * with {@code respawn} as a new client player at the same place (which shows a new skin),
     * then its abilities, health, experience, inventory, effects and operator level again;
     * without, only the latter (after a plugin sent its own respawn packet).
     */
    public void refresh(boolean respawn) {
        int status = SoulPlayers.refresh(Ctx.current(), Native.scratch().uuid(uuid), respawn ? 1 : 0);
        if (status == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            Layer.server.scheduler.onWorld(worldId(), () -> {
                if (isOnline()) {
                    Ctx.check(
                            SoulPlayers.refresh(Ctx.current(), Native.scratch().uuid(uuid), respawn ? 1 : 0),
                            "Player.refreshPlayer");
                }
            });
        } else if (status != SoulCore.status.NOT_FOUND) {
            Ctx.check(status, "Player.refreshPlayer");
        }
    }

    /**
     * Paper's {@code internalTeleport}: the server moves the player (it gets its position with
     * the server's teleport id) without a {@code PlayerTeleportEvent}.
     */
    public boolean teleportSilently(Location to) {
        teleportsFired.incrementAndGet();
        if (!teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN, false)) {
            teleportsFired.updateAndGet(n -> Math.max(0, n - 1));
            return false;
        }
        return true;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDisplayName() {
        return displayName != null ? displayName : name;
    }

    @Override
    public void setDisplayName(String name) {
        displayName = name;
        displayComponent =
                name == null ? null : LegacyComponentSerializer.legacySection().deserialize(name);
        sendDisplayName();
    }

    @Override
    public Component name() {
        return Component.text(getName());
    }

    @Override
    public Component displayName() {
        return displayComponent != null ? displayComponent : Component.text(name);
    }

    @Override
    public void displayName(Component name) {
        displayComponent = name;
        displayName =
                name == null ? null : LegacyComponentSerializer.legacySection().serialize(name);
        sendDisplayName();
    }

    /** {@code players.set_display_name}: the name the player's chat messages show (null: the name), as Paper's chat type binding. */
    private void sendDisplayName() {
        var s = Native.scratch();
        try {
            SoulPlayers.set_display_name(
                    Native.plugin,
                    s.uuid(uuid),
                    displayComponent == null
                            ? s.text("", SoulCore.text_format.PLAIN)
                            : EntityApi.json(s, Texts.json(displayComponent)));
        } catch (UnsupportedOperationException e) {
            olderServer("display names in chat");
        }
    }

    @Override
    public String getPlayerListName() {
        return listName != null ? listName : name;
    }

    @Override
    public void setPlayerListName(String name) {
        listName = name;
        sendListName(name == null ? null : Texts.legacyJson(name));
    }

    /** {@code players.set_list_name}: everyone's player list shows it (null: the name). */
    private void sendListName(String json) {
        var s = Native.scratch();
        try {
            SoulPlayers.set_list_name(
                    Native.plugin,
                    s.uuid(uuid),
                    json == null ? s.text("", SoulCore.text_format.PLAIN) : EntityApi.json(s, json));
        } catch (UnsupportedOperationException e) {
            olderServer("player list names and their order");
        }
    }

    private static final Set<String> OLDER_SERVER = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A feature the server is too old for (the layer is newer): plugins keep working, the
     * feature is not shown; the operator is told once.
     */
    static void olderServer(String what) {
        if (OLDER_SERVER.add(what)) {
            Native.log(
                    SoulCore.log_level.WARN,
                    "This server is older than the Open Bukkit Layer: " + what
                            + " set by plugins are not shown; update the server");
        }
    }

    private int listOrder;

    @Override
    public int getPlayerListOrder() {
        return listOrder;
    }

    @Override
    public void setPlayerListOrder(int order) {
        if (order < 0) {
            throw new IllegalArgumentException("order cannot be negative");
        }
        listOrder = order;
        try {
            SoulPlayers.set_list_order(Native.plugin, Native.scratch().uuid(uuid), order);
        } catch (UnsupportedOperationException e) {
            olderServer("player list names and their order");
        }
    }

    @Override
    public Component playerListName() {
        return LegacyComponentSerializer.legacySection().deserialize(getPlayerListName());
    }

    @Override
    public void playerListName(Component name) {
        listName =
                name == null ? null : LegacyComponentSerializer.legacySection().serialize(name);
        sendListName(name == null ? null : Texts.json(name));
    }

    @Override
    public EntityType getType() {
        return EntityType.PLAYER;
    }

    @Override
    public boolean isOnline() {
        return Layer.server.players.get(uuid) == this;
    }

    @Override
    public boolean isConnected() {
        return isOnline();
    }

    @Override
    public boolean isValid() {
        return isOnline();
    }

    @Override
    public Player getPlayer() {
        return isOnline() ? this : null;
    }

    @Override
    public boolean hasPlayedBefore() {
        long[] t = VOfflinePlayer.playTimes(uuid);
        return t == null || t[0] != 0;
    }

    @Override
    public long getFirstPlayed() {
        long[] t = VOfflinePlayer.playTimes(uuid);
        return t == null ? joined : t[1];
    }

    @Override
    public long getLastPlayed() {
        long[] t = VOfflinePlayer.playTimes(uuid);
        return t == null ? 0 : t[2];
    }

    @Override
    public long getLastLogin() {
        long[] t = VOfflinePlayer.playTimes(uuid);
        return t == null ? joined : t[3];
    }

    @Override
    public long getLastSeen() {
        return System.currentTimeMillis();
    }

    @Override
    public boolean isBanned() {
        return VOfflinePlayer.onList(SoulServer.access_list.BAN, uuid, name);
    }

    @Override
    public boolean isWhitelisted() {
        return VOfflinePlayer.whitelisted(uuid);
    }

    // ----- Plugin messages

    @Override
    public void sendPluginMessage(Plugin source, String channel, byte[] message) {
        validateOutgoing(source, channel, message);
        // As CraftPlayer: legacy names such as "BungeeCord" go out as their namespaced form.
        sendPayload(org.bukkit.plugin.messaging.StandardMessenger.validateAndCorrectChannel(channel), message);
    }

    /**
     * As Bukkit's check of an outgoing plugin message, but a channel the plugin never registered
     * is registered for it with a warning (Paper refuses the message; plugins ported from mods
     * such as TPS HUD forget it).
     */
    static void validateOutgoing(Plugin source, String channel, byte[] message) {
        var messenger = Layer.server.getMessenger();
        if (source != null
                && channel != null
                && source.isEnabled()
                && !messenger.isOutgoingChannelRegistered(source, channel)) {
            try {
                messenger.registerOutgoingPluginChannel(source, channel);
                source.getLogger()
                        .warning("sends on plugin channel " + channel + " without registering it: "
                                + "the Open Bukkit Layer registers it (Paper would refuse the message)");
            } catch (RuntimeException e) {
                // an invalid or reserved channel: the check below reports it
            }
        }
        org.bukkit.plugin.messaging.StandardMessenger.validatePluginMessage(messenger, source, channel, message);
    }

    /** Sends a custom payload (the client ignores channels it does not know). */
    void sendPayload(String channel, byte[] message) {
        var s = Native.scratch();
        MemorySegment data = s.alloc(Math.max(message.length, 1));
        MemorySegment.copy(message, 0, data, java.lang.foreign.ValueLayout.JAVA_BYTE, 0, message.length);
        MemorySegment bytes = s.alloc(SoulCore.Bytes.SIZE);
        bytes.set(java.lang.foreign.ValueLayout.ADDRESS, SoulCore.Bytes.ptr, data);
        bytes.set(java.lang.foreign.ValueLayout.JAVA_LONG, SoulCore.Bytes.len, message.length);
        SoulNetwork.send_plugin_message(Native.plugin, s.uuid(uuid), s.str(channel), bytes);
    }

    /** Tells the client the channels the server's plugins listen on ({@code minecraft:register}). */
    void registerChannels() {
        Set<String> incoming = Layer.server.getMessenger().getIncomingChannels();
        if (!incoming.isEmpty()) {
            sendPayload(
                    "minecraft:register",
                    String.join("\0", incoming).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Override
    public Set<String> getListeningPluginChannels() {
        return Set.copyOf(channels);
    }

    // ----- Messages

    private void send(String text, int format) {
        var s = Native.scratch();
        SoulPlayers.send_message(Native.plugin, s.uuid(uuid), s.text(text, format));
    }

    @Override
    public void sendMessage(String message) {
        if (message == null) {
            return;
        }
        if (message.indexOf('§') < 0) {
            send(message, SoulCore.text_format.PLAIN);
        } else {
            send(Texts.legacyJson(message), SoulCore.text_format.JSON);
        }
    }

    @Override
    public void sendMessage(String... messages) {
        for (String m : messages) {
            sendMessage(m);
        }
    }

    @Override
    public void sendMessage(UUID sender, String message) {
        sendMessage(message);
    }

    @Override
    public void sendMessage(UUID sender, String... messages) {
        sendMessage(messages);
    }

    @Override
    public void sendMessage(Component message) {
        send(Texts.json(message), SoulCore.text_format.JSON);
    }

    @Override
    public void sendRawMessage(String message) {
        sendMessage(message);
    }

    final VConversations conversations = new VConversations();

    // ----- Conversations (VConversations)

    @Override
    public boolean isConversing() {
        return conversations.isConversing();
    }

    @Override
    public void acceptConversationInput(String input) {
        conversations.accept(input);
    }

    @Override
    public boolean beginConversation(org.bukkit.conversations.Conversation conversation) {
        return conversations.begin(conversation);
    }

    @Override
    public void abandonConversation(org.bukkit.conversations.Conversation conversation) {
        conversations.remove(conversation);
    }

    @Override
    public void abandonConversation(
            org.bukkit.conversations.Conversation conversation,
            org.bukkit.conversations.ConversationAbandonedEvent details) {
        conversations.abandon(conversation, details);
    }

    @Override
    public void kickPlayer(String reason) {
        var s = Native.scratch();
        SoulPlayers.kick(
                Native.plugin, s.uuid(uuid), EntityApi.json(s, Texts.legacyJson(reason == null ? "" : reason)));
    }

    @Override
    public void kick(Component reason) {
        var s = Native.scratch();
        SoulPlayers.kick(
                Native.plugin,
                s.uuid(uuid),
                EntityApi.json(s, Texts.json(reason == null ? Component.empty() : reason)));
    }

    @Override
    public void kick() {
        kick(Component.translatable("multiplayer.disconnect.kicked"));
    }

    @Override
    public boolean performCommand(String command) {
        return Layer.server.dispatchCommand(this, command);
    }

    /** As Paper: a command line runs as the player's command, other text is said in chat. */
    @Override
    public void chat(String message) {
        if (message.startsWith("/")) {
            performCommand(message.substring(1));
            return;
        }
        var s = Native.scratch();
        // as Paper: a plugin's line is a system message, which no decoration event sees
        Events.Chat.API.set(Boolean.TRUE);
        try {
            Ctx.check(SoulPlayers.chat(Ctx.current(), s.uuid(getUniqueId()), s.str(message)), "Player.chat");
        } finally {
            Events.Chat.API.remove();
        }
    }

    /** The address while online, kept for the quit handlers that ask after the player left (CraftBukkit keeps it too). */
    private volatile InetSocketAddress address;

    @Override
    public InetSocketAddress getAddress() {
        var s = Native.scratch();
        String[] text = new String[1];
        int status = Native.forEach(
                sink -> SoulPlayers.client(Native.plugin, s.uuid(uuid), sink),
                info -> text[0] = Native.string(info.asSlice(SoulPlayers.ClientInfo.address, SoulCore.Str.SIZE)));
        if (status != SoulCore.status.OK || text[0] == null || text[0].isEmpty()) {
            return address;
        }
        address = socketAddress(text[0]);
        return address;
    }

    /** An address as the server writes it ({@code ip:port}, an IPv6 address in brackets). */
    private static InetSocketAddress socketAddress(String text) {
        int colon = text.lastIndexOf(':');
        String host = text;
        int port = 0;
        if (colon > 0 && colon > text.lastIndexOf(']')) {
            host = text.substring(0, colon);
            try {
                port = Integer.parseInt(text.substring(colon + 1));
            } catch (NumberFormatException e) {
                port = 0;
            }
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        return new InetSocketAddress(host, port);
    }

    // ----- Permissions

    @Override
    public boolean isPermissionSet(String name) {
        return perm.isPermissionSet(name);
    }

    @Override
    public boolean isPermissionSet(Permission p) {
        return perm.isPermissionSet(p);
    }

    @Override
    public boolean hasPermission(String name) {
        return perm.hasPermission(name);
    }

    @Override
    public boolean hasPermission(Permission p) {
        return perm.hasPermission(p);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value) {
        return perm.addAttachment(plugin, name, value);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin) {
        return perm.addAttachment(plugin);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value, int ticks) {
        return perm.addAttachment(plugin, name, value, ticks);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, int ticks) {
        return perm.addAttachment(plugin, ticks);
    }

    @Override
    public void removeAttachment(PermissionAttachment attachment) {
        perm.removeAttachment(attachment);
    }

    /** The operator state the permissions were last calculated with: -1 before the first. */
    private volatile int calculatedOp = -1;

    @Override
    public void recalculatePermissions() {
        calculatedOp = isOp() ? 1 : 0;
        perm.recalculatePermissions();
    }

    /** Recalculates the permissions when the operator state changed (op, deop), as Paper does. */
    void checkOp() {
        if ((isOp() ? 1 : 0) != calculatedOp) {
            recalculatePermissions();
        }
    }

    @Override
    public Set<PermissionAttachmentInfo> getEffectivePermissions() {
        return perm.getEffectivePermissions();
    }

    /** What the server knows about the player (on any thread); null while it is in no world. */
    private MemorySegment info() {
        var s = Native.scratch();
        MemorySegment info = s.alloc(SoulPlayers.PlayerInfo.SIZE);
        info.set(JAVA_INT, SoulPlayers.PlayerInfo.size, (int) SoulPlayers.PlayerInfo.SIZE);
        return SoulPlayers.info(Native.plugin, s.uuid(uuid), info) == SoulCore.status.OK ? info : null;
    }

    @Override
    public boolean isOp() {
        if (Native.host.byteSize() == 0) {
            return false;
        }
        MemorySegment info = info();
        return info != null && info.get(JAVA_INT, SoulPlayers.PlayerInfo.op_level) >= 1;
    }

    @Override
    public void setOp(boolean value) {
        if (value != isOp()) {
            // at once and without the commands' broadcast, as Paper
            VOfflinePlayer.setOnList(SoulServer.access_list.OPERATOR, uuid, name, value, "");
        }
    }

    @Override
    public org.bukkit.Location getRespawnLocation(boolean loadLocationAndValidate) {
        String snbt = NativeAccess.entityData(this);
        return snbt == null
                ? null
                : VOfflinePlayer.respawn(Snbt.compound(snbt).get("respawn"), loadLocationAndValidate);
    }

    /**
     * The player's respawn point (bed, respawn anchor or {@code /spawnpoint}) as saved in its
     * data ({@code respawn}), without checking that the bed or anchor is still there; null
     * without one or when its world is not loaded.
     */
    @Override
    public org.bukkit.Location getPotentialRespawnLocation() {
        String snbt = NativeAccess.entityData(this);
        if (snbt == null
                || !(Snbt.compound(snbt).get("respawn") instanceof java.util.Map<?, ?> respawn)
                || !(respawn.get("dimension") instanceof String dimension)
                || !(respawn.get("pos") instanceof int[] pos)
                || pos.length != 3) {
            return null;
        }
        for (org.bukkit.World w : Layer.server.getWorlds()) {
            if (((VWorld) w).dimensionKey().equals(dimension)) {
                float yaw = respawn.get("yaw") instanceof Number n ? n.floatValue() : 0;
                float pitch = respawn.get("pitch") instanceof Number n ? n.floatValue() : 0;
                return new Location(w, pos[0], pos[1], pos[2], yaw, pitch);
            }
        }
        return null;
    }

    /** What the client last reported in {@code client_information}; null before it said. */
    volatile ClientEvents.Options clientOptions;
    /** The status the client reported last for a resource pack, null before any. */
    volatile org.bukkit.event.player.PlayerResourcePackStatusEvent.Status resourcePackStatus;

    @Override
    public org.bukkit.event.player.PlayerResourcePackStatusEvent.Status getResourcePackStatus() {
        return resourcePackStatus;
    }

    private ClientEvents.Options options() {
        ClientEvents.Options o = clientOptions;
        return o == null ? ClientEvents.Options.DEFAULT : o;
    }

    @Override
    public String getLocale() {
        return options().locale();
    }

    @Override
    public java.util.Locale locale() {
        java.util.Locale l = net.kyori.adventure.translation.Translator.parseLocale(getLocale());
        return l == null ? java.util.Locale.US : l;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getClientOption(com.destroystokyo.paper.ClientOption<T> option) {
        return (T) options().value(option);
    }

    @Override
    public int getClientViewDistance() {
        return options().viewDistance();
    }

    /** The plugin scoreboard this player sees; null for the server's main scoreboard. */
    private VPluginScoreboard scoreboard;

    @Override
    public synchronized org.bukkit.scoreboard.Scoreboard getScoreboard() {
        return scoreboard == null ? VScoreboard.MAIN : scoreboard;
    }

    @Override
    public synchronized void setScoreboard(org.bukkit.scoreboard.Scoreboard board) {
        if (board == null) {
            throw new IllegalArgumentException("Scoreboard cannot be null");
        }
        if (!(board instanceof VPluginScoreboard) && board != VScoreboard.MAIN) {
            throw new IllegalArgumentException("Unknown scoreboard " + board);
        }
        VPluginScoreboard next = board instanceof VPluginScoreboard p ? p : null;
        if (next == scoreboard) {
            return;
        }
        if (scoreboard != null) {
            scoreboard.hide(getUniqueId(), true);
        }
        scoreboard = next;
        if (next != null) {
            next.show(getUniqueId());
        }
    }

    /** The player left: its plugin scoreboard no longer sends to it. */
    synchronized void leaveScoreboard() {
        if (scoreboard != null) {
            scoreboard.hide(getUniqueId(), false);
            scoreboard = null;
        }
    }

    @Override
    public float getFlySpeed() {
        return (float) get(SoulEntities.prop.PLAYER_FLY_SPEED) * 2;
    }

    @Override
    public void setFlySpeed(float value) {
        if (value < -1 || value > 1) {
            throw new IllegalArgumentException(value + " is not between -1 and 1");
        }
        if (Math.abs(value / 2 - get(SoulEntities.prop.PLAYER_FLY_SPEED)) > 1e-6) {
            set(SoulEntities.prop.PLAYER_FLY_SPEED, value / 2);
        }
    }

    @Override
    public float getWalkSpeed() {
        return (float) get(SoulEntities.prop.PLAYER_WALK_SPEED) * 2;
    }

    @Override
    public void setWalkSpeed(float value) {
        if (value < -1 || value > 1) {
            throw new IllegalArgumentException(value + " is not between -1 and 1");
        }
        if (Math.abs(value / 2 - get(SoulEntities.prop.PLAYER_WALK_SPEED)) > 1e-6) {
            set(SoulEntities.prop.PLAYER_WALK_SPEED, value / 2);
        }
    }

    private org.bukkit.inventory.PlayerInventory inventory;

    /** The hand slot ({@code /item} name) a running interaction is about, and its item. */
    private String eventHandSlot;

    private VItemStack eventHandItem;

    void eventHand(String slot, org.bukkit.inventory.ItemStack item) {
        eventHandSlot = slot;
        // The event's item mirrors the hand, as Paper's does: its changes are written after the event.
        eventHandItem = item == null || item.isEmpty()
                ? null
                : VItemStack.of(item)
                        .mirror(
                                (VPlayerInventory) getInventory(),
                                "weapon.offhand".equals(slot) ? 40 : VPlayerInventory.MAIN_HAND);
    }

    /** The item of a slot the core lent out to the running interaction, or null. */
    VItemStack eventSlot(String slot) {
        return Events.depth > 0 && slot.equals(eventHandSlot) ? eventHandItem : null;
    }

    @Override
    public boolean isGliding() {
        return get(SoulEntities.prop.GLIDING) != 0;
    }

    /** Vanilla's player: never swimming while flying or as a spectator. */
    @Override
    public boolean isSwimming() {
        return get(SoulEntities.prop.SWIMMING) != 0 && !isFlying() && getGameMode() != org.bukkit.GameMode.SPECTATOR;
    }

    @Override
    public boolean isSneaking() {
        return get(SoulEntities.prop.SNEAKING) != 0;
    }

    /** The client sets its own crouching again with its next input, as in Paper. */
    @Override
    public void setSneaking(boolean sneak) {
        set(SoulEntities.prop.SNEAKING, sneak ? 1 : 0);
    }

    @Override
    public boolean isSprinting() {
        return get(SoulEntities.prop.SPRINTING) != 0;
    }

    @Override
    public void setSprinting(boolean sprinting) {
        set(SoulEntities.prop.SPRINTING, sprinting ? 1 : 0);
    }

    /** A level event (Vanilla's sounds and particles of blocks and mobs) for this player only. */
    @Override
    public void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, int data) {
        ClientPackets.send(uuid, VParticles.levelEvent(effect, location, VParticles.effectData(effect, data)));
    }

    @Override
    public <T> void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, T data) {
        ClientPackets.send(uuid, VParticles.levelEvent(effect, location, VParticles.effectData(effect, data)));
    }

    /** Particles for this player only. */
    @Override
    public <T> void spawnParticle(
            org.bukkit.Particle particle,
            double x,
            double y,
            double z,
            int count,
            double offsetX,
            double offsetY,
            double offsetZ,
            double extra,
            double extraY,
            double extraZ,
            T data,
            boolean force,
            org.bukkit.Particle.RandomizationType randomization) {
        if (particle == null) {
            throw new IllegalArgumentException("Particle cannot be null");
        }
        VParticles.checkRandomization(randomization);
        VParticles.send(uuid, VParticles.text(particle, data), x, y, z, count, offsetX, offsetY, offsetZ, extra, force);
    }

    @Override
    public void setPlayerTime(long time, boolean relative) {
        // Plugins call this on every move (PlotMe): an unchanged time costs nothing.
        if (time == getPlayerTimeOffset() && relative == isPlayerTimeRelative()) {
            return;
        }
        set(relative ? SoulEntities.prop.PLAYER_TIME : SoulEntities.prop.PLAYER_TIME_FIXED, time);
    }

    @Override
    public boolean isPlayerTimeRelative() {
        return get(SoulEntities.prop.PLAYER_TIME_FIXED) == 0;
    }

    @Override
    public long getPlayerTimeOffset() {
        return (long) get(SoulEntities.prop.PLAYER_TIME);
    }

    @Override
    public void setPlayerWeather(org.bukkit.WeatherType type) {
        if (type == getPlayerWeather()) {
            return;
        }
        set(SoulEntities.prop.PLAYER_WEATHER, type == org.bukkit.WeatherType.DOWNFALL ? 2 : 1);
    }

    @Override
    public org.bukkit.WeatherType getPlayerWeather() {
        return switch ((int) get(SoulEntities.prop.PLAYER_WEATHER)) {
            case 1 -> org.bukkit.WeatherType.CLEAR;
            case 2 -> org.bukkit.WeatherType.DOWNFALL;
            default -> null;
        };
    }

    @Override
    public int getNoDamageTicks() {
        return (int) get(SoulEntities.prop.NO_DAMAGE_TICKS);
    }

    @Override
    public void setNoDamageTicks(int ticks) {
        set(SoulEntities.prop.NO_DAMAGE_TICKS, ticks);
    }

    // Food regeneration and starvation rates (soulshale.entities 1.3); a server without them runs
    // Vanilla's fixed 10, 80 and 80 ticks.

    /**
     * Whether the server keeps per-player food rates (asked once the first rate is used), and
     * their properties (soulshale.entities 1.3, newer than the generated bindings).
     */
    private static final class FoodRates {
        static final boolean ON =
                !Native.table(SoulEntities.NAME, SoulEntities.MAJOR, 3).equals(MemorySegment.NULL);
        static final int SATURATED = 80;
        static final int UNSATURATED = 81;
        static final int STARVATION = 82;
    }

    @Override
    public int getSaturatedRegenRate() {
        return foodRate(FoodRates.SATURATED, 10);
    }

    @Override
    public void setSaturatedRegenRate(int ticks) {
        setFoodRate(FoodRates.SATURATED, ticks, 10, "HumanEntity.setSaturatedRegenRate");
    }

    @Override
    public int getUnsaturatedRegenRate() {
        return foodRate(FoodRates.UNSATURATED, 80);
    }

    @Override
    public void setUnsaturatedRegenRate(int ticks) {
        setFoodRate(FoodRates.UNSATURATED, ticks, 80, "HumanEntity.setUnsaturatedRegenRate");
    }

    @Override
    public int getStarvationRate() {
        return foodRate(FoodRates.STARVATION, 80);
    }

    @Override
    public void setStarvationRate(int ticks) {
        setFoodRate(FoodRates.STARVATION, ticks, 80, "HumanEntity.setStarvationRate");
    }

    private int foodRate(int prop, int vanilla) {
        return FoodRates.ON ? (int) get(prop) : vanilla;
    }

    private void setFoodRate(int prop, int ticks, int vanilla, String what) {
        if (FoodRates.ON) {
            set(prop, Math.max(ticks, 0));
        } else if (ticks != vanilla) {
            throw new UnsupportedOperationException(
                    "Open Bukkit Layer: " + what + " is not implemented yet (only Vanilla's " + vanilla + " ticks)");
        }
    }

    @Override
    public void resetPlayerTime() {
        setPlayerTime(0, true);
    }

    @Override
    public void resetPlayerWeather() {
        if (getPlayerWeather() != null) {
            set(SoulEntities.prop.PLAYER_WEATHER, 0);
        }
    }

    // ----- Menus

    /** The menu the player has open (null: its own inventory), and one being opened by a plugin. */
    VInventoryView openView;

    /** Why a plugin closes the menu while the core closes it ({@code InventoryCloseEvent.getReason}). */
    org.bukkit.event.inventory.InventoryCloseEvent.Reason closeReason;

    /** The core's close event of a plugin's close came (nested) and was fired. */
    boolean closeFired;

    /** The stack in hand of the throw about to launch a projectile ({@code PlayerLaunchProjectileEvent}). */
    org.bukkit.inventory.ItemStack launchStack;
    /** True while the layer opens a plugin menu: the core's close and open events of it are the layer's. */
    boolean openingMenu;

    VInventoryView pendingView;

    /** The item in a slot of the open menu, null when no menu is open. */
    VItemStack menuSlot(int slot) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(8);
        if (SoulInventories.menu_slot(Ctx.current(), s.uuid(uuid), slot, out) != SoulCore.status.OK) {
            return null;
        }
        String snbt = Api.take(out.get(JAVA_LONG, 0));
        return VItemStack.fromSnbt(snbt.isEmpty() ? "{}" : snbt);
    }

    /**
     * Puts an item into a slot of the open menu: at once, also inside the player's own click
     * event (the server lends it the menu); after the event where the server cannot.
     */
    void sendMenuSlot(int slot, VItemStack stack) {
        String snbt = stack == null || stack.isEmpty() ? "" : stack.toSnbt();
        java.util.function.IntSupplier send = () -> {
            long handle = Api.stack(snbt);
            try {
                var s = Native.scratch();
                return SoulInventories.set_menu_slot(Ctx.current(), s.uuid(uuid), slot, handle);
            } finally {
                Api.release(handle);
            }
        };
        atOnceOrAfter(send);
    }

    /**
     * Paper's {@code containerMenu.broadcastChanges()}: the changed inventory slots fire their events now. Where the
     * server cannot (inside an event, an older server) the player's next tick reports them.
     */
    void broadcastChanges() {
        try {
            SoulInventories.broadcast_changes(Ctx.current(), Native.scratch().uuid(uuid));
        } catch (UnsupportedOperationException e) {
            // an older server: the next tick reports the changes
        }
    }

    /** Runs a menu write now; inside an event where the server refuses it, after the event. */
    // ReturnValueIgnored: the write is retried for its effect; a status after the event has no caller to go to.
    @SuppressWarnings("ReturnValueIgnored")
    private void atOnceOrAfter(java.util.function.IntSupplier write) {
        int status = write.getAsInt();
        if (status == SoulCore.status.WRONG_OWNER && Events.depth > 0) {
            Layer.server.scheduler.onWorld(worldId(), write::getAsInt);
        }
    }

    /** The player's own inventory as a view. */
    VInventoryView ownView() {
        return VInventoryView.create(
                this, VMenuInventory.create(this, "minecraft:inventory"), Component.translatable("container.crafting"));
    }

    @Override
    public org.bukkit.inventory.InventoryView getOpenInventory() {
        if (NmsMode.running()) {
            org.bukkit.inventory.InventoryView plugin = NmsMode.pluginMenuView(uuid);
            if (plugin != null) {
                return plugin;
            }
        }
        return openView != null ? openView : ownView();
    }

    @Override
    public org.bukkit.inventory.InventoryView openInventory(org.bukkit.inventory.Inventory inventory) {
        if (inventory instanceof VPlayerInventory) {
            return getOpenInventory();
        }
        if (!(inventory instanceof VCustomInventory custom)) {
            throw new UnsupportedOperationException(
                    "Open Bukkit Layer: only inventories made by Bukkit.createInventory can be opened yet");
        }
        VInventoryView view = VInventoryView.create(this, custom, custom.title);
        openView(view);
        return view;
    }

    @Override
    public void openInventory(org.bukkit.inventory.InventoryView view) {
        if (view == null) {
            return;
        }
        if (!equals(view.getPlayer())) {
            throw new IllegalArgumentException("InventoryView must belong to the opening player");
        }
        org.bukkit.event.inventory.InventoryType top = view.getTopInventory().getType();
        if (top == org.bukkit.event.inventory.InventoryType.CRAFTING
                || top == org.bukkit.event.inventory.InventoryType.CREATIVE) {
            // The player's own inventory: what was open closes, as when the client opens its inventory.
            closeInventory();
            return;
        }
        if (view instanceof VInventoryView v && v.top instanceof VCustomInventory) {
            openView(VInventoryView.create(this, v.top, v.title));
        } else if (VMenuTypes.pluginWorkstation(view) && ((VInventoryView) view).player == this) {
            openView((VInventoryView) view);
        } else if (view != null) {
            openInventory(view.getTopInventory());
        }
    }

    private void openView(VInventoryView view) {
        Runnable open = () -> {
            if (NmsMode.running()) {
                NmsMode.dropPluginMenu(uuid);
            }
            // A plugin inventory's menu, or a workstation's (its own slots).
            VCustomInventory custom = view.top instanceof VCustomInventory c ? c : null;
            // As Paper's openInventory: the open menu makes way without an InventoryCloseEvent
            // (Paper fires only InventoryOpenEvent when a plugin opens one menu over another);
            // the core's open event would re-enter this plugin call and be dropped, so the layer
            // fires it.
            VInventoryView old = openView;
            if (old != null) {
                menuClosed();
            }
            var opening = new org.bukkit.event.inventory.InventoryOpenEvent(view);
            // As on Paper, the opening player is among the inventory's viewers during the event.
            boolean viewing = custom != null && custom.viewers.contains(this);
            if (custom != null && !viewing) {
                custom.viewers.add(this);
            }
            Layer.server.pluginManager.callEvent(opening);
            if (custom != null && !viewing) {
                custom.viewers.remove(this);
            }
            if (opening.isCancelled()) {
                if (old != null) {
                    SoulInventories.close_menu(Ctx.current(), Native.scratch().uuid(uuid));
                }
                return;
            }
            // Serialising the title may use the scratch arena itself: build every text before it.
            String menuType = custom != null ? custom.menuType() : ((VMenuInventory) view.top).menuType;
            String title = Texts.json(view.title);
            long container = custom != null ? custom.container() : 0;
            if (custom != null && container == 0) {
                Native.log(SoulCore.log_level.WARN, "Could not make the menu's container for " + name);
                return;
            }
            var s = Native.scratch();
            MemorySegment spec = s.alloc(SoulInventories.MenuSpec.SIZE);
            spec.fill((byte) 0);
            spec.set(JAVA_INT, SoulInventories.MenuSpec.size, (int) SoulInventories.MenuSpec.SIZE);
            MemorySegment.copy(s.str(menuType), 0, spec, SoulInventories.MenuSpec.menu_type, SoulCore.Str.SIZE);
            MemorySegment.copy(EntityApi.json(s, title), 0, spec, SoulInventories.MenuSpec.title, SoulCore.Text.SIZE);
            MemorySegment.copy(
                    s.items(s.alloc(SoulInventories.SlotItem.SIZE), 0),
                    0,
                    spec,
                    SoulInventories.MenuSpec.items,
                    SoulCore.Items.SIZE);
            spec.set(JAVA_LONG, SoulInventories.MenuSpec.container, container);
            if (view.top instanceof VMenuInventory m) {
                if (m.bound != null) {
                    spec.set(JAVA_INT, SoulInventories.MenuSpec.bound, 1);
                    spec.set(JAVA_INT, SoulInventories.MenuSpec.block + SoulCore.BlockPos.x, m.bound.getBlockX());
                    spec.set(JAVA_INT, SoulInventories.MenuSpec.block + SoulCore.BlockPos.y, m.bound.getBlockY());
                    spec.set(JAVA_INT, SoulInventories.MenuSpec.block + SoulCore.BlockPos.z, m.bound.getBlockZ());
                }
                if (m.merchant != null) {
                    MemorySegment.copy(
                            s.str(m.merchant.offersSnbt()),
                            0,
                            spec,
                            SoulInventories.MenuSpec.offers,
                            SoulCore.Str.SIZE);
                    m.merchant.trader = this;
                }
            }
            pendingView = view;
            if (custom != null) {
                custom.viewers.add(this);
            }
            MemorySegment windowId = s.alloc(4);
            int status;
            openingMenu = true;
            try {
                status = SoulInventories.open_menu(Ctx.current(), s.uuid(uuid), spec, windowId);
            } finally {
                openingMenu = false;
            }
            if (status == SoulCore.status.OK && pendingView == view) {
                view.containerId = windowId.get(JAVA_INT, 0);
                openView = view;
            } else {
                if (status != SoulCore.status.OK) {
                    Native.log(
                            SoulCore.log_level.WARN, "Could not open a menu for " + name + " (status " + status + ")");
                }
                if (custom != null) {
                    custom.viewerLeft(this);
                }
            }
            pendingView = null;
        };
        if (Events.inMenuEvent) {
            Layer.server.scheduler.onWorld(worldId(), open);
        } else {
            open.run();
        }
    }

    /** The open menu closed (its event, or the player left). */
    void menuClosed() {
        VInventoryView view = openView;
        openView = null;
        if (view != null && view.top instanceof VMenuInventory m && m.merchant != null && m.merchant.trader == this) {
            m.merchant.trader = null;
        }
        if (view != null && view.top instanceof VCustomInventory custom) {
            custom.viewerLeft(this);
        }
    }

    @Override
    public void closeInventory(org.bukkit.event.inventory.InventoryCloseEvent.Reason reason) {
        Runnable close = () -> {
            if (NmsMode.running() && NmsMode.closePluginMenu(uuid)) {
                return;
            }
            VInventoryView view = openView;
            if (view != null && view.top instanceof VMenuInventory m && m.merchant != null) {
                // The trades' uses, read while the menu is still open.
                m.merchant.refresh();
            }
            closeReason = reason;
            closeFired = false;
            try {
                SoulInventories.close_menu(Ctx.current(), Native.scratch().uuid(uuid));
            } finally {
                closeReason = null;
            }
            // Where the core's close event re-entered this plugin call it was dropped: fire it here.
            // With no menu open, Paper closes the player's own inventory view, with its event.
            if (!closeFired) {
                Layer.server.pluginManager.callEvent(new org.bukkit.event.inventory.InventoryCloseEvent(
                        view != null ? view : getOpenInventory(), reason));
            }
            if (openView == view) {
                menuClosed();
            }
        };
        if (Events.inMenuEvent) {
            Layer.server.scheduler.onWorld(worldId(), close);
        } else {
            close.run();
        }
    }

    @Override
    public void closeInventory() {
        closeInventory(org.bukkit.event.inventory.InventoryCloseEvent.Reason.PLUGIN);
    }

    /** {@code InventoryView.setTitle} of the open menu: its screen opens again with the title. */
    void sendMenuTitle(Component title) {
        String json = Texts.json(title);
        Runnable send = () -> {
            var s = Native.scratch();
            SoulInventories.set_menu_title(Ctx.current(), s.uuid(uuid), EntityApi.json(s, json));
        };
        if (Events.inMenuEvent) {
            Layer.server.scheduler.onWorld(worldId(), send);
        } else {
            send.run();
        }
    }

    @Override
    public org.bukkit.inventory.ItemStack getItemOnCursor() {
        if (NmsMode.running() && NmsMode.pluginMenuView(uuid) instanceof org.bukkit.inventory.InventoryView plugin) {
            return plugin.getCursor();
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(8);
        // Where the server cannot lend the player to an event: the event's cursor (or one set since).
        if (SoulInventories.menu_cursor(Ctx.current(), s.uuid(uuid), out) != SoulCore.status.OK) {
            return openView != null ? openView.getCursor() : VItemStack.empty();
        }
        String snbt = Api.take(out.get(JAVA_LONG, 0));
        return snbt.isEmpty() ? VItemStack.empty() : VItemStack.fromSnbt(snbt);
    }

    @Override
    public void setItemOnCursor(org.bukkit.inventory.ItemStack item) {
        if (NmsMode.running() && NmsMode.pluginMenuView(uuid) instanceof org.bukkit.inventory.InventoryView plugin) {
            plugin.setCursor(item);
            return;
        }
        if (openView != null) {
            openView.cursor(item);
        }
        String snbt = item == null || item.isEmpty() ? "" : VItemStack.of(item).toSnbt();
        atOnceOrAfter(() -> {
            long handle = Api.stack(snbt);
            try {
                return SoulInventories.set_menu_cursor(
                        Ctx.current(), Native.scratch().uuid(uuid), handle);
            } finally {
                Api.release(handle);
            }
        });
    }

    @Override
    public org.bukkit.inventory.Inventory getEnderChest() {
        if (enderChest == null) {
            enderChest = VEnderChest.create(this);
        }
        return enderChest;
    }

    private org.bukkit.inventory.Inventory enderChest;

    /** As CraftBukkit: the player's inventory, which is also its equipment. */
    @Override
    public org.bukkit.inventory.EntityEquipment getEquipment() {
        return (org.bukkit.inventory.EntityEquipment) getInventory();
    }

    /** The entity a spectator watches through; the server does not report it yet, so none. */
    @Override
    public org.bukkit.entity.Entity getSpectatorTarget() {
        return null;
    }

    @Override
    public org.bukkit.inventory.PlayerInventory getInventory() {
        if (inventory == null) {
            inventory = VPlayerInventory.create(this);
        }
        return inventory;
    }

    @Override
    public void updateCommands() {
        SoulCommands.update(Native.plugin, Native.scratch().uuid(uuid));
    }

    // ----- Game state

    private volatile boolean sleepingIgnored;

    @Override
    public void setSleepingIgnored(boolean ignored) {
        sleepingIgnored = ignored;
        Native.scratch();
        int status = Api.setProp(uuid, SoulEntities.prop.PLAYER_SLEEPING_IGNORED, ignored ? 1 : 0);
        if (status == SoulCore.status.WRONG_OWNER) {
            Layer.server.scheduler.onWorld(worldId(), () -> {
                if (isOnline() && sleepingIgnored == ignored) {
                    Native.scratch();
                    Api.setProp(uuid, SoulEntities.prop.PLAYER_SLEEPING_IGNORED, ignored ? 1 : 0);
                }
            });
        }
    }

    /** Bukkit's compass target; null: the world spawn. Kept by the layer, not sent to the client. */
    private volatile org.bukkit.Location compassTarget;

    /** A block position, as Paper keeps it. */
    @Override
    public void setCompassTarget(org.bukkit.Location target) {
        compassTarget = target == null
                ? null
                : new org.bukkit.Location(
                        target.getWorld(), target.getBlockX(), target.getBlockY(), target.getBlockZ());
    }

    /** As Paper: the compass points to the world spawn of the player's join or last respawn until a plugin sets it. */
    void resetCompassTarget() {
        try {
            setCompassTarget(getWorld().getSpawnLocation());
        } catch (RuntimeException e) {
            compassTarget = null;
        }
    }

    @Override
    public org.bukkit.Location getCompassTarget() {
        org.bukkit.Location target = compassTarget;
        return target != null ? target.clone() : getWorld().getSpawnLocation();
    }

    @Override
    public boolean isSleepingIgnored() {
        return sleepingIgnored;
    }

    /**
     * Set when the quit event starts: the world has let the player go while the quit handlers run,
     * and tasks on other threads (AuthMe's restore after quit) still see the player online.
     */
    volatile boolean leaving;
    /**
     * The last value read per property. While the player's own action fires an event (breaking,
     * placing, using), the core lends the player out and its properties cannot be read; handlers
     * then see the last known value (Vanilla's defaults before the first read).
     */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Double> lastProps =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Vanilla's values of a new player, for properties not read yet. */
    private static final java.util.Map<Integer, Double> PROP_DEFAULTS = java.util.Map.of(
            SoulEntities.prop.HEALTH,
            20.0,
            SoulEntities.prop.MAX_HEALTH,
            20.0,
            SoulEntities.prop.PLAYER_FOOD,
            20.0,
            SoulEntities.prop.PLAYER_SATURATION,
            5.0,
            SoulEntities.prop.PLAYER_FLY_SPEED,
            0.05,
            SoulEntities.prop.PLAYER_WALK_SPEED,
            0.1,
            SoulEntities.prop.AIR,
            300.0);

    private double lastProp(int prop) {
        Double last = lastProps.get(prop);
        return last != null ? last : PROP_DEFAULTS.getOrDefault(prop, 0.0);
    }

    /** Values set where the world could not be written (plugin commands, other threads), until the world takes them. */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Double> pendingProps =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** A property the server may lack: where it cannot be read now (an async task), the last value read, else {@code fallback}. */
    double get(int prop, double fallback) {
        Double pending = pendingProps.get(prop);
        if (pending != null) {
            return pending;
        }
        Native.scratch();
        int[] status = new int[1];
        double v = Api.prop(uuid, prop, status);
        if (status[0] == SoulCore.status.OK) {
            lastProps.put(prop, v);
            return v;
        }
        Double last = lastProps.get(prop);
        return last != null ? last : fallback;
    }

    double get(int prop) {
        Double pending = pendingProps.get(prop);
        if (pending != null) {
            return pending;
        }
        Native.scratch();
        int[] status = new int[1];
        double v = Api.prop(uuid, prop, status);
        if (status[0] == SoulCore.status.OK) {
            lastProps.put(prop, v);
            return v;
        }
        // INVALID_ARGUMENT: in the event of its own action (a move, a click) the player is not
        // readable as a player. NOT_FOUND: the player is in no world right now (left or leaving,
        // dead and not respawned, between worlds); Paper's player object still answers then
        // (WorldGuard's heal flag reads the health of every online player in a sync task).
        if (status[0] == SoulCore.status.INVALID_ARGUMENT
                || status[0] == SoulCore.status.NOT_FOUND
                || (Events.depth > 0 || leaving || !isOnline()) && status[0] == SoulCore.status.WRONG_OWNER) {
            return lastProp(prop);
        }
        if (status[0] == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the player's world (a plugin command, an async task): the last value read.
            return lastProp(prop);
        }
        Ctx.check(status[0], "Player property " + prop);
        return 0;
    }

    void set(int prop, double value) {
        set(prop, value, false);
    }

    /** Sets a property; {@code refusable}: a refusal of the server (a cancelled event) is no error. */
    void set(int prop, double value, boolean refusable) {
        int w = worldId();
        Native.scratch();
        int status = Api.setProp(uuid, prop, value);
        if (status == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the player's world (a plugin command, an async task): the world takes the
            // change in its next tick; until then the getters see the new value.
            Double mine = value;
            pendingProps.put(prop, mine);
            lastProps.put(prop, value);
            Layer.server.scheduler.onWorld(w, () -> {
                try {
                    if (isOnline()) {
                        Native.scratch();
                        Ctx.check(Api.setProp(uuid, prop, value), "Player property " + prop);
                    }
                } finally {
                    pendingProps.remove(prop, mine);
                }
            });
            return;
        }
        if (status == SoulCore.status.NOT_FOUND) {
            // A player in no world right now: left or leaving (AuthMe restores its flight in the
            // quit event or a task after it), dead and not respawned, between worlds. The change
            // is kept for the getters, as Paper's player object keeps it.
            lastProps.put(prop, value);
            return;
        }
        if (refusable && status == SoulCore.status.ERROR) {
            return;
        }
        if (status == SoulCore.status.INVALID_ARGUMENT) {
            // a value the server refuses (negative no-damage ticks): Paper's field takes it
            lastProps.put(prop, value);
            return;
        }
        Ctx.check(status, "Player property " + prop);
    }

    /** A player's custom name: kept here (the server has none for players; clients do not show it). */
    private volatile net.kyori.adventure.text.Component playerCustomName;

    @Override
    public net.kyori.adventure.text.Component customName() {
        return playerCustomName;
    }

    @Override
    public void customName(net.kyori.adventure.text.Component name) {
        playerCustomName = name;
    }

    @Override
    public GameMode getGameMode() {
        // players.info answers on any thread (LuckPerms reads the game mode asynchronously).
        MemorySegment info = info();
        if (info == null) {
            // Before the player is in a world (pre-login, login): the mode a new player gets.
            return Bukkit.getDefaultGameMode();
        }
        int mode = info.get(JAVA_INT, SoulPlayers.PlayerInfo.game_mode);
        return switch (mode) {
            case 1 -> GameMode.CREATIVE;
            case 2 -> GameMode.ADVENTURE;
            case 3 -> GameMode.SPECTATOR;
            default -> GameMode.SURVIVAL;
        };
    }

    @Override
    public void setGameMode(GameMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("GameMode cannot be null");
        }
        // Paper: the change event's cause is PLUGIN; a cancelled change leaves the mode, quietly.
        PlayerEvents.GAME_MODE_BY_PLUGIN.set(Boolean.TRUE);
        try {
            set(
                    SoulEntities.prop.PLAYER_GAME_MODE,
                    switch (mode) {
                        case CREATIVE -> 1;
                        case ADVENTURE -> 2;
                        case SPECTATOR -> 3;
                        default -> 0;
                    },
                    true);
        } finally {
            PlayerEvents.GAME_MODE_BY_PLUGIN.remove();
        }
    }

    @Override
    public double getHealth() {
        return get(SoulEntities.prop.HEALTH);
    }

    /** {@link #setHealthScale}: the health the client shows its hearts for (kept, not sent: the client shows real health). */
    private volatile double healthScale = 20.0;

    private volatile boolean healthScaled;

    @Override
    public double getHealthScale() {
        return healthScale;
    }

    @Override
    public void setHealthScale(double scale) {
        if (!(scale > 0)) {
            throw new IllegalArgumentException("Must be greater than 0");
        }
        healthScale = scale;
        healthScaled = true;
    }

    @Override
    public boolean isHealthScaled() {
        return healthScaled;
    }

    @Override
    public void setHealthScaled(boolean scaled) {
        healthScaled = scaled;
    }

    @Override
    public void setHealth(double health) {
        if (health != 0) {
            set(SoulEntities.prop.HEALTH, health);
            return;
        }
        // The death this causes comes without a hurt: Paper plays no death sound for it.
        Boolean before = SET_HEALTH_DEATH.get();
        SET_HEALTH_DEATH.set(Boolean.TRUE);
        try {
            set(SoulEntities.prop.HEALTH, health);
        } finally {
            SET_HEALTH_DEATH.set(before);
        }
    }

    /** Set while {@code setHealth(0)} kills the player. */
    static final ThreadLocal<Boolean> SET_HEALTH_DEATH = new ThreadLocal<>();

    @Override
    public int getFoodLevel() {
        return (int) get(SoulEntities.prop.PLAYER_FOOD);
    }

    @Override
    public void setFoodLevel(int value) {
        set(SoulEntities.prop.PLAYER_FOOD, value);
    }

    @Override
    public boolean getAllowFlight() {
        return get(SoulEntities.prop.PLAYER_MAY_FLY) != 0;
    }

    @Override
    public void setAllowFlight(boolean flight) {
        // Taking flight away also lands the player (the core ends the flight).
        set(SoulEntities.prop.PLAYER_MAY_FLY, flight ? 1 : 0);
    }

    @Override
    public boolean isFlying() {
        return get(SoulEntities.prop.PLAYER_FLYING) != 0;
    }

    @Override
    public void setFlying(boolean value) {
        if (value && !getAllowFlight()) {
            throw new IllegalArgumentException("Player is not allowed to fly (check #getAllowFlight())");
        }
        if (value != isFlying()) {
            set(SoulEntities.prop.PLAYER_FLYING, value ? 1 : 0);
        }
    }

    @Override
    public int getLevel() {
        return (int) get(SoulEntities.prop.PLAYER_XP_LEVEL);
    }

    @Override
    public float getExp() {
        return (float) get(SoulEntities.prop.PLAYER_XP_PROGRESS);
    }

    @Override
    public int getTotalExperience() {
        return (int) get(SoulEntities.prop.PLAYER_XP_TOTAL);
    }

    // ----- Statistics

    private int statistic(String criteria) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(
                SoulPlayers.statistic(Ctx.current(), s.uuid(uuid), s.str(criteria), out),
                "Player statistic " + criteria);
        return out.get(JAVA_INT, 0);
    }

    private void statistic(String criteria, int value) {
        if (value < 0) {
            throw new IllegalArgumentException("Value must be greater than or equal to 0");
        }
        write(
                () -> {
                    var s = Native.scratch();
                    return SoulPlayers.set_statistic(Ctx.current(), s.uuid(uuid), s.str(criteria), value);
                },
                "Player statistic " + criteria);
    }

    private void add(String criteria, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        statistic(criteria, (int) Math.min(Integer.MAX_VALUE, (long) statistic(criteria) + amount));
    }

    private void subtract(String criteria, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        statistic(criteria, statistic(criteria) - amount);
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic) {
        return statistic(VStatistics.criteria(statistic));
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        return statistic(VStatistics.criteria(statistic, material));
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        return statistic(VStatistics.criteria(statistic, entityType));
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, int newValue) {
        statistic(VStatistics.criteria(statistic), newValue);
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int newValue) {
        statistic(VStatistics.criteria(statistic, material), newValue);
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int newValue) {
        statistic(VStatistics.criteria(statistic, entityType), newValue);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic) {
        add(VStatistics.criteria(statistic), 1);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, int amount) {
        add(VStatistics.criteria(statistic), amount);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        add(VStatistics.criteria(statistic, material), 1);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int amount) {
        add(VStatistics.criteria(statistic, material), amount);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        add(VStatistics.criteria(statistic, entityType), 1);
    }

    @Override
    public void incrementStatistic(
            org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int amount) {
        add(VStatistics.criteria(statistic, entityType), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic) {
        subtract(VStatistics.criteria(statistic), 1);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, int amount) {
        subtract(VStatistics.criteria(statistic), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        subtract(VStatistics.criteria(statistic, material), 1);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int amount) {
        subtract(VStatistics.criteria(statistic, material), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        subtract(VStatistics.criteria(statistic, entityType), 1);
    }

    @Override
    public void decrementStatistic(
            org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int amount) {
        subtract(VStatistics.criteria(statistic, entityType), amount);
    }

    // ----- Teleports

    /** Teleports of plugins whose {@code PlayerTeleportEvent} fired in the call, not yet moved by the server. */
    final java.util.concurrent.atomic.AtomicInteger teleportsFired = new java.util.concurrent.atomic.AtomicInteger();

    /** The cause of a teleport this layer started, for its {@code PlayerTeleportEvent}. */
    PlayerTeleportEvent.TeleportCause takeTeleportCause() {
        PlayerTeleportEvent.TeleportCause c = teleportCause;
        teleportCause = null;
        return c;
    }

    @Override
    public boolean teleport(Location location) {
        return teleport(location, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    @Override
    public boolean teleport(Location location, PlayerTeleportEvent.TeleportCause cause) {
        return teleport(location, cause, true);
    }

    /**
     * A teleport whose {@code PlayerTeleportEvent} fires in the call ({@code fireNow}) or, as Paper's
     * rotations and asynchronous teleports, when the server moves the player.
     */
    boolean teleport(Location location, PlayerTeleportEvent.TeleportCause cause, boolean fireNow) {
        if (location == null || location.getWorld() == null) {
            // as Paper's player: a location and its world are required
            throw new IllegalArgumentException("location" + (location == null ? "" : ".world") + " cannot be null");
        }
        if (!isOnline()) {
            return false;
        }
        Location to = location;
        // As Paper: the event fires in the call; the server moves the player later and its own
        // event for this teleport is not fired again.
        boolean fired = fireNow && Events.listens(PlayerTeleportEvent.class);
        if (fired) {
            PlayerTeleportEvent event = new PlayerTeleportEvent(this, getLocation(), to.clone(), cause);
            if (!ApiEvents.call(event) || event.getTo() == null) {
                return false;
            }
            to = event.getTo().getWorld() == null ? event.getTo().clone() : event.getTo();
            if (to.getWorld() == null) {
                to.setWorld(getWorld());
            }
        }
        org.bukkit.util.Vector before = super.getVelocity();
        double[] motion = {before.getX(), before.getY(), before.getZ()};
        var s = Native.scratch();
        MemorySegment loc = EntityApi.location(s, to, worldId());
        teleportCause = cause;
        org.bukkit.World from = getWorld();
        int status = SoulPlayers.move_to(Native.plugin, s.uuid(uuid), loc);
        if (status != SoulCore.status.OK) {
            teleportCause = null;
            return false;
        }
        if (fired) {
            teleportsFired.incrementAndGet();
        }
        movedFrom = null;
        if (to.getWorld() != from) {
            teleportedTo = to.clone();
            teleportTick = Layer.server.getCurrentTick();
        }
        teleportMotion = new double[] {Layer.server.getCurrentTick(), motion[0], motion[1], motion[2]};
        return true;
    }

    /**
     * The tick of the last teleport and the server's motion when it was asked for: Paper's
     * teleport stops the player at once, the server when it moves the player.
     */
    private volatile double[] teleportMotion;

    /** Whether {@code motion} is still the one before a teleport of this tick: Paper answers no motion then. */
    boolean stoppedByTeleport(double x, double y, double z) {
        double[] t = teleportMotion;
        return t != null && t[0] == Layer.server.getCurrentTick() && t[1] == x && t[2] == y && t[3] == z;
    }

    @Override
    public org.bukkit.util.Vector getVelocity() {
        org.bukkit.util.Vector v = super.getVelocity();
        return stoppedByTeleport(v.getX(), v.getY(), v.getZ()) ? new org.bukkit.util.Vector() : v;
    }

    @Override
    public void setVelocity(org.bukkit.util.Vector velocity) {
        super.setVelocity(velocity);
        teleportMotion = null;
    }

    /**
     * Where the player was before the movement packet whose {@code PlayerMoveEvent} runs now;
     * null outside one. As on Paper, the player's location in the event is still that one
     * (anti-cheats compare it with the event's {@code from}); the server may not have moved
     * the player's entity for earlier packets of this tick yet.
     */
    Location movedFrom;
    /** With {@link #movedFrom}: the packet's {@code onGround}, which Paper has applied already. */
    boolean movedOnGround;
    /** Where the last fired {@code PlayerMoveEvent} left the player (Paper's next {@code from}); null: none. */
    Location moveEventAt;
    /** Where the last movement packet took the player: a next move from elsewhere was moved by the server. */
    Location movePacketTo;

    /** A teleport to another world that the server applies in a later tick; null when none waits. */
    private Location teleportedTo;

    private int teleportTick;

    /**
     * Where a teleport to another world goes while the server has not moved the player yet:
     * Paper moves it at once, so reads right after the teleport answer the target.
     */
    Location pendingTeleport() {
        Location to = teleportedTo;
        if (to == null) {
            return null;
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulCore.Location.SIZE);
        boolean arrived = SoulEntities.location(Ctx.current(), s.uuid(uuid), out) == SoulCore.status.OK
                && Layer.server.world(EntityApi.worldIndex(out, SoulCore.Location.world)) == to.getWorld();
        if (arrived || !isOnline() || Layer.server.getCurrentTick() > teleportTick + 100) {
            teleportedTo = null;
            return null;
        }
        return to;
    }

    @Override
    public boolean teleport(org.bukkit.entity.Entity destination) {
        return teleport(destination.getLocation());
    }

    @Override
    public boolean teleport(org.bukkit.entity.Entity destination, PlayerTeleportEvent.TeleportCause cause) {
        return teleport(destination.getLocation(), cause);
    }

    // ----- Food, experience, hands

    @Override
    public float getSaturation() {
        return (float) get(SoulEntities.prop.PLAYER_SATURATION);
    }

    @Override
    public void setSaturation(float value) {
        set(SoulEntities.prop.PLAYER_SATURATION, Math.max(0, Math.min(value, getFoodLevel())));
    }

    @Override
    public float getExhaustion() {
        return (float) get(SoulEntities.prop.PLAYER_EXHAUSTION);
    }

    @Override
    public void setExhaustion(float value) {
        set(SoulEntities.prop.PLAYER_EXHAUSTION, Math.max(0, Math.min(value, 40)));
    }

    @Override
    public void setLevel(int level) {
        set(SoulEntities.prop.PLAYER_XP_LEVEL, Math.max(0, level));
    }

    @Override
    public void setExp(float exp) {
        if (exp < 0 || exp > 1) {
            throw new IllegalArgumentException("Experience progress must be between 0.0 and 1.0 (" + exp + ")");
        }
        set(SoulEntities.prop.PLAYER_XP_PROGRESS, exp);
    }

    /** Points from a level to the next (Vanilla's getXpNeededForNextLevel). */
    private static int xpNeeded(int level) {
        return level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    @Override
    public int getExpToLevel() {
        return xpNeeded(getLevel());
    }

    /** Vanilla's giveExperiencePoints: level and progress, and the death screen score grows by the points. */
    @Override
    public void giveExp(int amount, boolean applyMending) {
        if (amount != 0) {
            setDeathScreenScore(getDeathScreenScore() + amount);
        }
        int level = getLevel();
        float progress = getExp() + (float) amount / xpNeeded(level);
        while (progress < 0) {
            float points = progress * xpNeeded(level);
            if (level > 0) {
                level--;
                progress = 1 + points / xpNeeded(level);
            } else {
                progress = 0;
            }
        }
        while (progress >= 1) {
            progress = (progress - 1) * xpNeeded(level);
            level++;
            progress /= xpNeeded(level);
        }
        setLevel(level);
        set(SoulEntities.prop.PLAYER_XP_PROGRESS, progress);
    }

    @Override
    public void giveExpLevels(int amount) {
        int level = getLevel() + amount;
        if (level < 0) {
            setLevel(0);
            set(SoulEntities.prop.PLAYER_XP_PROGRESS, 0);
        } else {
            setLevel(level);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public org.bukkit.inventory.ItemStack getItemInHand() {
        return getInventory().getItemInMainHand();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setItemInHand(org.bukkit.inventory.ItemStack item) {
        getInventory().setItemInMainHand(item);
    }

    @Override
    public org.bukkit.inventory.MainHand getMainHand() {
        return options().mainHand();
    }

    @Override
    public void updateInventory() {
        // The server keeps the client's inventory in sync after every change a plugin makes.
    }

    @Override
    public String getScoreboardEntryName() {
        return name;
    }

    @Override
    public void remove() {
        throw new UnsupportedOperationException("Calling Entity#remove on players produces undefined (bad) behavior");
    }

    /** CraftBukkit's {@code getPlayerTime}: the world's time plus the offset, or its day start plus it. */
    @Override
    public long getPlayerTime() {
        long time = getWorld().getFullTime();
        long offset = getPlayerTimeOffset();
        return isPlayerTimeRelative() ? time + offset : time - Math.floorMod(time, 24000L) + offset;
    }

    @Override
    public int getPing() {
        MemorySegment info = info();
        return info == null ? 0 : info.get(JAVA_INT, SoulPlayers.PlayerInfo.ping);
    }

    @Override
    public int getProtocolVersion() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(SoulNetwork.protocol_version(Native.plugin, out), "Player.getProtocolVersion");
        return out.get(JAVA_INT, 0);
    }

    // ----- Eyes and what the player looks at

    @Override
    public double getEyeHeight() {
        return getEyeHeight(false);
    }

    @Override
    public double getEyeHeight(boolean ignorePose) {
        // Vanilla's player dimensions: standing 1.62, crouching 1.27.
        return !ignorePose && isSneaking() ? 1.27 : 1.62;
    }

    @Override
    public Location getEyeLocation() {
        Location at = getLocation();
        at.setY(at.getY() + getEyeHeight());
        return at;
    }

    private List<org.bukkit.block.Block> lineOfSight(
            java.util.Set<org.bukkit.Material> transparent, int maxDistance, int maxLength) {
        if (maxDistance > 120) {
            maxDistance = 120;
        }
        List<org.bukkit.block.Block> blocks = new ArrayList<>();
        java.util.Iterator<org.bukkit.block.Block> it = new org.bukkit.util.BlockIterator(this, maxDistance);
        while (it.hasNext()) {
            org.bukkit.block.Block block = it.next();
            blocks.add(block);
            if (maxLength != 0 && blocks.size() > maxLength) {
                blocks.remove(0);
            }
            org.bukkit.Material type = block.getType();
            if (transparent == null ? !type.isAir() : !transparent.contains(type)) {
                break;
            }
        }
        return blocks;
    }

    @Override
    public List<org.bukkit.block.Block> getLineOfSight(
            java.util.Set<org.bukkit.Material> transparent, int maxDistance) {
        return lineOfSight(transparent, maxDistance, 0);
    }

    @Override
    public org.bukkit.block.Block getTargetBlock(java.util.Set<org.bukkit.Material> transparent, int maxDistance) {
        List<org.bukkit.block.Block> blocks = lineOfSight(transparent, maxDistance, 1);
        return blocks.get(0);
    }

    @Override
    public List<org.bukkit.block.Block> getLastTwoTargetBlocks(
            java.util.Set<org.bukkit.Material> transparent, int maxDistance) {
        return lineOfSight(transparent, maxDistance, 2);
    }

    @Override
    public org.bukkit.block.Block getTargetBlockExact(int maxDistance, org.bukkit.FluidCollisionMode mode) {
        org.bukkit.util.RayTraceResult hit = rayTraceBlocks(maxDistance, mode);
        return hit == null ? null : hit.getHitBlock();
    }

    @Override
    public org.bukkit.util.RayTraceResult rayTraceBlocks(double maxDistance, org.bukkit.FluidCollisionMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("Fluid collision mode cannot be null");
        }
        Location eye = getEyeLocation();
        return getWorld().rayTraceBlocks(eye, eye.getDirection(), maxDistance, mode, false);
    }

    // ----- Titles, action bar, tab list

    @Override
    @SuppressWarnings("deprecation")
    public void sendTitle(String title, String subtitle) {
        sendTitle(title, subtitle, 10, 70, 20);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void sendTitle(String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        var s = Native.scratch();
        MemorySegment spec = s.alloc(SoulPlayers.TitleSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulPlayers.TitleSpec.size, (int) SoulPlayers.TitleSpec.SIZE);
        spec.asSlice(SoulPlayers.TitleSpec.title, SoulCore.Text.SIZE)
                .copyFrom(EntityApi.json(s, title == null || title.isEmpty() ? "" : Texts.legacyJson(title)));
        spec.asSlice(SoulPlayers.TitleSpec.subtitle, SoulCore.Text.SIZE)
                .copyFrom(EntityApi.json(s, subtitle == null || subtitle.isEmpty() ? "" : Texts.legacyJson(subtitle)));
        spec.set(JAVA_INT, SoulPlayers.TitleSpec.fade_in_ticks, fadeIn < 0 ? 10 : fadeIn);
        spec.set(JAVA_INT, SoulPlayers.TitleSpec.stay_ticks, stay < 0 ? 70 : stay);
        spec.set(JAVA_INT, SoulPlayers.TitleSpec.fade_out_ticks, fadeOut < 0 ? 20 : fadeOut);
        SoulPlayers.send_title(Native.plugin, s.uuid(uuid), spec);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void sendActionBar(String message) {
        var s = Native.scratch();
        SoulPlayers.send_action_bar(
                Native.plugin, s.uuid(uuid), EntityApi.json(s, Texts.legacyJson(message == null ? "" : message)));
    }

    // ----- Adventure's boss bars (VBossBars sends them)

    @Override
    public void showBossBar(net.kyori.adventure.bossbar.BossBar bar) {
        VBossBars.show(uuid, VEntityKinds.notNull(bar, "Boss bar"));
    }

    @Override
    public void hideBossBar(net.kyori.adventure.bossbar.BossBar bar) {
        VBossBars.hide(uuid, VEntityKinds.notNull(bar, "Boss bar"));
    }

    @Override
    public Iterable<? extends net.kyori.adventure.bossbar.BossBar> activeBossBars() {
        return VBossBars.shownTo(uuid);
    }

    @Override
    public void sendActionBar(Component message) {
        var s = Native.scratch();
        SoulPlayers.send_action_bar(
                Native.plugin,
                s.uuid(uuid),
                EntityApi.json(s, Texts.json(message == null ? Component.empty() : message)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void sendActionBar(char alternateChar, String message) {
        sendActionBar(org.bukkit.ChatColor.translateAlternateColorCodes(alternateChar, message));
    }

    private String tabHeader = "";
    private String tabFooter = "";

    @Override
    @SuppressWarnings("deprecation")
    public void setPlayerListHeaderFooter(String header, String footer) {
        tabHeader = header == null ? "" : header;
        tabFooter = footer == null ? "" : footer;
        TAB_LISTS.remove(uuid);
        var s = Native.scratch();
        SoulPlayers.set_tab_list(
                Native.plugin,
                s.uuid(uuid),
                EntityApi.json(s, Texts.legacyJson(tabHeader)),
                EntityApi.json(s, Texts.legacyJson(tabFooter)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setPlayerListHeader(String header) {
        setPlayerListHeaderFooter(header, tabFooter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setPlayerListFooter(String footer) {
        setPlayerListHeaderFooter(tabHeader, footer);
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getPlayerListHeader() {
        return tabText(0, tabHeader);
    }

    /** A part of the tab list as a legacy string: the one last sent as a component, else the one set; null when empty. */
    private String tabText(int part, String set) {
        net.kyori.adventure.text.Component[] tab = TAB_LISTS.get(uuid);
        if (tab != null) {
            String text = tab[part] == null
                    ? ""
                    : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                            .serialize(tab[part]);
            return text.isEmpty() ? null : text;
        }
        return set.isEmpty() ? null : set;
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getPlayerListFooter() {
        return tabText(1, tabFooter);
    }

    // ----- Sounds

    /** The host's sound source of a category. */
    static int source(org.bukkit.SoundCategory category) {
        return switch (category == null ? org.bukkit.SoundCategory.MASTER : category) {
            case MASTER -> SoulPlayers.sound_source.MASTER;
            case MUSIC -> SoulPlayers.sound_source.MUSIC;
            case RECORDS -> SoulPlayers.sound_source.RECORD;
            case WEATHER -> SoulPlayers.sound_source.WEATHER;
            case BLOCKS -> SoulPlayers.sound_source.BLOCK;
            case HOSTILE -> SoulPlayers.sound_source.HOSTILE;
            case NEUTRAL -> SoulPlayers.sound_source.NEUTRAL;
            case PLAYERS -> SoulPlayers.sound_source.PLAYER;
            case AMBIENT -> SoulPlayers.sound_source.AMBIENT;
            case VOICE -> SoulPlayers.sound_source.VOICE;
            case UI -> SoulPlayers.sound_source.UI;
        };
    }

    /** Plays a sound (key such as {@code minecraft:entity.experience_orb.pickup}) to this player. */
    void sound(String key, int source, double x, double y, double z, float volume, float pitch, long seed) {
        var s = Native.scratch();
        MemorySegment spec = s.alloc(SoulPlayers.SoundSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulPlayers.SoundSpec.size, (int) SoulPlayers.SoundSpec.SIZE);
        spec.asSlice(SoulPlayers.SoundSpec.sound, SoulCore.Str.SIZE).copyFrom(s.str(key));
        spec.set(JAVA_INT, SoulPlayers.SoundSpec.source, source);
        spec.set(JAVA_DOUBLE, SoulPlayers.SoundSpec.pos + SoulCore.Vec3.x, x);
        spec.set(JAVA_DOUBLE, SoulPlayers.SoundSpec.pos + SoulCore.Vec3.y, y);
        spec.set(JAVA_DOUBLE, SoulPlayers.SoundSpec.pos + SoulCore.Vec3.z, z);
        spec.set(java.lang.foreign.ValueLayout.JAVA_FLOAT, SoulPlayers.SoundSpec.volume, volume);
        spec.set(java.lang.foreign.ValueLayout.JAVA_FLOAT, SoulPlayers.SoundSpec.pitch, pitch);
        spec.set(java.lang.foreign.ValueLayout.JAVA_LONG, SoulPlayers.SoundSpec.seed, seed);
        SoulPlayers.play_sound(Native.plugin, s.uuid(uuid), spec);
    }

    static String soundKey(org.bukkit.Sound sound) {
        return sound.key().asString();
    }

    @Override
    public void playSound(
            Location location,
            org.bukkit.Sound sound,
            org.bukkit.SoundCategory category,
            float volume,
            float pitch,
            long seed) {
        if (location != null && sound != null) {
            sound(
                    soundKey(sound),
                    source(category),
                    location.getX(),
                    location.getY(),
                    location.getZ(),
                    volume,
                    pitch,
                    seed);
        }
    }

    @Override
    public void playSound(
            Location location, org.bukkit.Sound sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        playSound(
                location,
                sound,
                category,
                volume,
                pitch,
                java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }

    @Override
    public void playSound(
            Location location, String sound, org.bukkit.SoundCategory category, float volume, float pitch, long seed) {
        if (location != null && sound != null) {
            sound(sound, source(category), location.getX(), location.getY(), location.getZ(), volume, pitch, seed);
        }
    }

    @Override
    public void playSound(
            Location location, String sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        playSound(
                location,
                sound,
                category,
                volume,
                pitch,
                java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }

    @Override
    public void playSound(
            org.bukkit.entity.Entity entity,
            org.bukkit.Sound sound,
            org.bukkit.SoundCategory category,
            float volume,
            float pitch,
            long seed) {
        playSound(entity.getLocation(), sound, category, volume, pitch, seed);
    }

    @Override
    public void playSound(
            org.bukkit.entity.Entity entity,
            org.bukkit.Sound sound,
            org.bukkit.SoundCategory category,
            float volume,
            float pitch) {
        playSound(entity.getLocation(), sound, category, volume, pitch);
    }

    @Override
    public void playSound(
            org.bukkit.entity.Entity entity,
            String sound,
            org.bukkit.SoundCategory category,
            float volume,
            float pitch,
            long seed) {
        playSound(entity.getLocation(), sound, category, volume, pitch, seed);
    }

    @Override
    public void playSound(
            org.bukkit.entity.Entity entity,
            String sound,
            org.bukkit.SoundCategory category,
            float volume,
            float pitch) {
        playSound(entity.getLocation(), sound, category, volume, pitch);
    }

    @Override
    public void stopSound(org.bukkit.SoundCategory category) {
        var s = Native.scratch();
        SoulPlayers.stop_sound(Native.plugin, s.uuid(uuid), s.str(""), source(category));
    }

    @Override
    public void stopSound(String sound, org.bukkit.SoundCategory category) {
        var s = Native.scratch();
        SoulPlayers.stop_sound(
                Native.plugin,
                s.uuid(uuid),
                s.str(sound == null ? "" : sound),
                category == null ? SoulPlayers.sound_source.ANY : source(category));
    }

    @Override
    public void stopAllSounds() {
        var s = Native.scratch();
        SoulPlayers.stop_sound(Native.plugin, s.uuid(uuid), s.str(""), SoulPlayers.sound_source.ANY);
    }

    @Override
    public String toString() {
        return "CraftPlayer{name=" + name + "}";
    }

    private final Player.Spigot spigot = new Player.Spigot() {
        @Override
        public java.net.InetSocketAddress getRawAddress() {
            return getAddress();
        }

        @Override
        public int getPing() {
            return VPlayer.this.getPing();
        }

        @Override
        public void sendMessage(net.md_5.bungee.api.chat.BaseComponent component) {
            VPlayer.this.sendMessage(Texts.bungee(component));
        }

        @Override
        public void sendMessage(net.md_5.bungee.api.chat.BaseComponent... components) {
            VPlayer.this.sendMessage(Texts.bungee(components));
        }

        @Override
        public void sendMessage(UUID sender, net.md_5.bungee.api.chat.BaseComponent component) {
            VPlayer.this.sendMessage(Texts.bungee(component));
        }

        @Override
        public void sendMessage(UUID sender, net.md_5.bungee.api.chat.BaseComponent... components) {
            VPlayer.this.sendMessage(Texts.bungee(components));
        }

        @Override
        public void sendMessage(
                net.md_5.bungee.api.ChatMessageType position, net.md_5.bungee.api.chat.BaseComponent component) {
            sendMessage(position, new net.md_5.bungee.api.chat.BaseComponent[] {component});
        }

        @Override
        public void sendMessage(
                net.md_5.bungee.api.ChatMessageType position, net.md_5.bungee.api.chat.BaseComponent... components) {
            if (position == net.md_5.bungee.api.ChatMessageType.ACTION_BAR) {
                sendActionBar(Texts.bungee(components));
            } else {
                VPlayer.this.sendMessage(Texts.bungee(components));
            }
        }

        @Override
        public void sendMessage(
                net.md_5.bungee.api.ChatMessageType position,
                UUID sender,
                net.md_5.bungee.api.chat.BaseComponent component) {
            sendMessage(position, component);
        }

        @Override
        public void sendMessage(
                net.md_5.bungee.api.ChatMessageType position,
                UUID sender,
                net.md_5.bungee.api.chat.BaseComponent... components) {
            sendMessage(position, components);
        }
    };

    @Override
    public Player.Spigot spigot() {
        return spigot;
    }
}
