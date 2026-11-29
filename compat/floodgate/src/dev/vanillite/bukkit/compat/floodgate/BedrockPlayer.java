// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit.compat.floodgate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.geysermc.floodgate.api.player.FloodgatePlayer;
import org.geysermc.floodgate.api.player.PropertyKey;
import org.geysermc.floodgate.util.DeviceOs;
import org.geysermc.floodgate.util.InputMode;
import org.geysermc.floodgate.util.LinkedPlayer;
import org.geysermc.floodgate.util.UiProfile;

/** A player of Vanillite's Bedrock frontend, from what the frontend learnt at the login. */
final class BedrockPlayer implements FloodgatePlayer {
    private final UUID uuid;
    private final String javaName;
    private final String username;
    private final String xuid;
    private final String version;
    private final String language;
    private final DeviceOs deviceOs;
    private final UiProfile uiProfile;
    private final InputMode inputMode;
    private final Map<String, Object> properties = new ConcurrentHashMap<>();

    private BedrockPlayer(UUID uuid, JsonObject facts) {
        this.uuid = uuid;
        javaName = text(facts, "javaName");
        username = text(facts, "username");
        xuid = text(facts, "xuid");
        version = text(facts, "version");
        language = text(facts, "language");
        deviceOs = DeviceOs.fromId(number(facts, "deviceOs"));
        uiProfile = UiProfile.fromId(number(facts, "uiProfile"));
        inputMode = InputMode.fromId(number(facts, "inputMode"));
    }

    /** The frontend's facts about a player; null for a Java player or one not online. */
    static BedrockPlayer lookup(UUID uuid) {
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(4096);
        if (Host.bedrock_player(Native.plugin, s.uuid(uuid), buf) != Abi.status.OK) {
            return null;
        }
        String json = Native.string(buf, true);
        if (json == null) {
            return null;
        }
        JsonElement facts = JsonParser.parseString(json);
        return facts.isJsonObject() ? new BedrockPlayer(uuid, facts.getAsJsonObject()) : null;
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static int number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : 0;
    }

    @Override
    public String getJavaUsername() {
        return javaName;
    }

    @Override
    public UUID getJavaUniqueId() {
        return uuid;
    }

    @Override
    public UUID getCorrectUniqueId() {
        return uuid;
    }

    @Override
    public String getCorrectUsername() {
        return javaName;
    }

    @Override
    public String getVersion() {
        return version;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getXuid() {
        return xuid;
    }

    @Override
    public DeviceOs getDeviceOs() {
        return deviceOs;
    }

    @Override
    public String getLanguageCode() {
        return language;
    }

    @Override
    public UiProfile getUiProfile() {
        return uiProfile;
    }

    @Override
    public InputMode getInputMode() {
        return inputMode;
    }

    @Override
    public boolean isFromProxy() {
        return false;
    }

    @Override
    public LinkedPlayer getLinkedPlayer() {
        return null;
    }

    @Override
    public boolean isLinked() {
        return false;
    }

    @Override
    public boolean hasProperty(PropertyKey key) {
        return properties.containsKey(key.getKey());
    }

    @Override
    public boolean hasProperty(String key) {
        return properties.containsKey(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getProperty(PropertyKey key) {
        return (T) properties.get(key.getKey());
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getProperty(String key) {
        return (T) properties.get(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T removeProperty(PropertyKey key) {
        return key.isRemovable() ? (T) properties.remove(key.getKey()) : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T removeProperty(String key) {
        return (T) properties.remove(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T addProperty(PropertyKey key, Object value) {
        if (properties.containsKey(key.getKey()) && !key.isChangeable()) {
            return null;
        }
        return (T) properties.put(key.getKey(), value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T addProperty(String key, Object value) {
        return (T) properties.put(key, value);
    }

    @Override
    public String toString() {
        return "FloodgatePlayer[" + username + " as " + javaName + ", " + deviceOs + "]";
    }
}
