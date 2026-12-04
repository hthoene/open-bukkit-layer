// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.connection.PlayerLoginConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;

/**
 * The connection of a player whose login is being validated ({@code PlayerConnectionValidateLoginEvent}):
 * the server has authenticated the profile (online mode) or taken the offline one, so both the
 * authenticated and the profile the client named are that profile. A plugin's {@link #disconnect}
 * refuses the login.
 */
final class VLoginConnection implements PlayerLoginConnection {
    private final VConfigConnection connection;
    private final PlayerProfile profile;

    VLoginConnection(PlayerProfile profile, InetAddress address) {
        this.connection = new VConfigConnection(profile, address);
        this.profile = profile;
    }

    /** The message of a plugin's {@link #disconnect}, null while the player may join. */
    Component kick() {
        return connection.kick;
    }

    @Override
    public PlayerProfile getAuthenticatedProfile() {
        return profile;
    }

    @Override
    public PlayerProfile getUnsafeProfile() {
        return profile;
    }

    @Override
    public CompletableFuture<byte[]> retrieveCookie(NamespacedKey key) {
        return connection.retrieveCookie(key);
    }

    @Override
    public void disconnect(Component reason) {
        connection.disconnect(reason);
    }

    @Override
    public boolean isConnected() {
        return connection.isConnected();
    }

    @Override
    public boolean isTransferred() {
        return connection.isTransferred();
    }

    @Override
    public SocketAddress getAddress() {
        return connection.getAddress();
    }

    @Override
    public InetSocketAddress getClientAddress() {
        return connection.getClientAddress();
    }

    @Override
    public InetSocketAddress getVirtualHost() {
        return connection.getVirtualHost();
    }

    @Override
    public InetSocketAddress getHAProxyAddress() {
        return connection.getHAProxyAddress();
    }
}
