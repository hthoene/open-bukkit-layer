// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit.compat.floodgate;

import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.impl.FormDefinition;
import org.geysermc.cumulus.form.impl.FormDefinitions;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;
import org.geysermc.floodgate.api.unsafe.Unsafe;

import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/** {@link FloodgateApi} on the server's Bedrock frontend (plugin ABI 1.22). */
final class VanilliteFloodgateApi implements FloodgateApi {
    static final VanilliteFloodgateApi INSTANCE = new VanilliteFloodgateApi();
    /** Whether the server reports Bedrock players (plugin ABI 1.22). */
    static final boolean SUPPORTED = Native.host.get(JAVA_SHORT, Abi.HostApi.abi_minor) >= 22;

    /** Online players looked up so far: the Bedrock player, or empty for a Java player. */
    private final Map<UUID, Optional<BedrockPlayer>> players = new ConcurrentHashMap<>();
    private volatile String prefix;

    private VanilliteFloodgateApi() {}

    void forget(UUID uuid) {
        players.remove(uuid);
    }

    @Override
    public String getPlayerPrefix() {
        String p = prefix;
        if (p == null) {
            var s = Native.scratch();
            MemorySegment buf = s.strBuf(256);
            String rule = Host.server_rule(Native.plugin, s.str("bedrock.name-prefix"), buf) == Abi.status.OK
                    ? Native.string(buf, true) : null;
            p = rule == null ? "." : rule.strip();
            if (p.length() >= 2 && p.startsWith("\"") && p.endsWith("\"")) {
                p = p.substring(1, p.length() - 1);
            }
            prefix = p;
        }
        return p;
    }

    @Override
    public Collection<FloodgatePlayer> getPlayers() {
        List<FloodgatePlayer> out = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            FloodgatePlayer fp = getPlayer(player.getUniqueId());
            if (fp != null) {
                out.add(fp);
            }
        }
        return out;
    }

    @Override
    public int getPlayerCount() {
        return getPlayers().size();
    }

    @Override
    public boolean isFloodgatePlayer(UUID uuid) {
        return getPlayer(uuid) != null;
    }

    @Override
    public FloodgatePlayer getPlayer(UUID uuid) {
        if (!SUPPORTED || uuid == null) {
            return null;
        }
        Optional<BedrockPlayer> known = players.get(uuid);
        if (known != null) {
            return known.orElse(null);
        }
        BedrockPlayer found = BedrockPlayer.lookup(uuid);
        // Remembered while online (forgotten on quit); before the join only Bedrock players.
        if (found != null || Bukkit.getPlayer(uuid) != null) {
            players.put(uuid, Optional.ofNullable(found));
        }
        return found;
    }

    @Override
    public UUID createJavaPlayerId(long xuid) {
        return new UUID(0, xuid);
    }

    @Override
    public boolean isFloodgateId(UUID uuid) {
        return uuid.getMostSignificantBits() == 0;
    }

    @Override
    public boolean sendForm(UUID uuid, Form form) {
        if (form == null) {
            return false;
        }
        FormDefinition<Form, ?, ?> definition = FormDefinitions.instance().definitionFor(form);
        String json = definition.codec().jsonData(form);
        return Forms.send(uuid, json, data -> definition.handleFormResponse(form, data));
    }

    @Override
    public boolean sendForm(UUID uuid, FormBuilder<?, ?, ?> formBuilder) {
        return sendForm(uuid, formBuilder.build());
    }

    @Override
    @Deprecated
    public boolean sendForm(UUID uuid, org.geysermc.cumulus.Form<?> form) {
        if (form == null) {
            return false;
        }
        return Forms.send(uuid, form.getJsonData(), data -> {
            var handler = form.getResponseHandler();
            if (handler != null) {
                handler.accept(data);
            }
        });
    }

    @Override
    @Deprecated
    public boolean sendForm(UUID uuid, org.geysermc.cumulus.util.FormBuilder<?, ?> formBuilder) {
        return sendForm(uuid, formBuilder.build());
    }

    /** The frontend cannot close a form a client shows. */
    @Override
    public boolean closeForm(UUID uuid) {
        return false;
    }

    /** Bedrock players cannot be sent to another server (yet). */
    @Override
    public boolean transferPlayer(UUID uuid, String address, int port) {
        return false;
    }

    /** The XUID of an online Bedrock player by gamertag; null for others (no web lookup). */
    @Override
    public CompletableFuture<Long> getXuidFor(String gamertag) {
        for (FloodgatePlayer p : getPlayers()) {
            if (p.getUsername().equalsIgnoreCase(gamertag) && !p.getXuid().isEmpty()) {
                try {
                    return CompletableFuture.completedFuture(Long.parseLong(p.getXuid()));
                } catch (NumberFormatException e) {
                    break;
                }
            }
        }
        return CompletableFuture.completedFuture(null);
    }

    /** The gamertag of an online Bedrock player by XUID; null for others (no web lookup). */
    @Override
    public CompletableFuture<String> getGamertagFor(long xuid) {
        String id = Long.toString(xuid);
        for (FloodgatePlayer p : getPlayers()) {
            if (p.getXuid().equals(id)) {
                return CompletableFuture.completedFuture(p.getUsername());
            }
        }
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public Unsafe unsafe() {
        return (player, id, data) -> {
            throw new UnsupportedOperationException(
                    "Vanillite: raw Bedrock packets are not offered (org.geysermc.floodgate.api.unsafe.Unsafe)");
        };
    }
}
