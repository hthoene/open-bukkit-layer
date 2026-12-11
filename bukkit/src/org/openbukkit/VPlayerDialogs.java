// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.dialog.DialogLike;
import org.bukkit.entity.Player;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulPlayers;
import org.openbukkit.jvm.Native;

/**
 * Dialogs on a player's screen ({@code Audience.showDialog} / {@code closeDialog}), sent by
 * the server as {@code /dialog} does; from another thread on the player's world.
 */
public interface VPlayerDialogs extends Player {
    @Override
    default void showDialog(DialogLike dialog) {
        String spec = VDialogs.spec(Objects.requireNonNull(dialog, "dialog"));
        onOwner("Player.showDialog", player -> {
            var s = Native.scratch();
            return SoulPlayers.show_dialog(Ctx.current(), s.uuid(player), s.str(spec));
        });
    }

    @Override
    default void closeDialog() {
        onOwner(
                "Player.closeDialog",
                player ->
                        SoulPlayers.clear_dialog(Ctx.current(), Native.scratch().uuid(player)));
    }

    private void onOwner(String what, java.util.function.ToIntFunction<UUID> call) {
        UUID player = getUniqueId();
        if (Ctx.current().address() != 0) {
            int status = call.applyAsInt(player);
            if (status != SoulCore.status.WRONG_OWNER) {
                Ctx.check(status, what);
                return;
            }
        }
        Layer.server.scheduler.onWorld(((VPlayer) this).worldId(), () -> {
            if (isOnline()) {
                Ctx.check(call.applyAsInt(player), what);
            }
        });
    }
}
