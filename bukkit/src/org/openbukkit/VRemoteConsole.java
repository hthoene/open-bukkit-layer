// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.invoke.MethodHandle;
import java.net.InetSocketAddress;
import org.bukkit.command.RemoteConsoleCommandSender;

/**
 * The sender of a command that came in over RCON, as {@code RemoteServerCommandEvent} hands it
 * out: the console's permissions, named {@code Rcon} as in Vanilla, with the client's address.
 */
public abstract class VRemoteConsole extends VServerSender implements RemoteConsoleCommandSender {
    private static final MethodHandle NEW = Impl.constructor(VRemoteConsole.class, InetSocketAddress.class);
    private final InetSocketAddress address;

    protected VRemoteConsole(InetSocketAddress address) {
        this.address = address;
    }

    static VRemoteConsole of(InetSocketAddress address) {
        try {
            return (VRemoteConsole) NEW.invokeExact(address);
        } catch (Throwable t) {
            throw org.openbukkit.jvm.Native.rethrow(t);
        }
    }

    @Override
    public String getName() {
        return "Rcon";
    }

    @Override
    public void setOp(boolean value) {
        throw new UnsupportedOperationException("Cannot change operator status of remote controller.");
    }

    @Override
    public InetSocketAddress getAddress() {
        return address;
    }
}
