// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerSlotStateChangedPacket;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.network.protocol.game.ServerboundRenameItemPacket;
import net.minecraft.network.protocol.game.ServerboundSelectBundleItemPacket;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.network.protocol.game.ServerboundSetBeaconPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * Menus that plugins run themselves: a plugin opened one of Mojang's menus (often its own
 * {@code AbstractContainerMenu} subclass, as InvSee++) for a player mirror, whose connection
 * told the client ({@code ClientboundOpenScreenPacket}). The client's packets for that screen
 * then belong to Mojang's menu, not to Soulshale: the layer hands them over on the network
 * thread ({@link #received}, Soulshale drops them), and at the start of the next tick they run
 * through Mojang's own handlers with Bukkit's click and close events, between syncs of the
 * players' inventories with Soulshale ({@link ShadowInventories}). Every tick the open menus
 * send their changes to the client, as {@code ServerPlayer.tick} does.
 */
final class ShadowMenus {
    private ShadowMenus() {}

    /** The container id of the plugin menu each player's client shows. */
    private static final Map<UUID, Integer> OPEN = new ConcurrentHashMap<>();
    /** Packets of plugin menus to run: the player and the packet. */
    private static final Queue<Object[]> PACKETS = new ConcurrentLinkedQueue<>();

    private static volatile boolean listening;

    static boolean any() {
        return !OPEN.isEmpty() || !PACKETS.isEmpty();
    }

    /** A packet a mirror's connection sends: a screen it opens, or closes. */
    static void sent(ServerPlayer player, Packet<?> packet) {
        UUID uuid = player.getUUID();
        if (packet instanceof ClientboundOpenScreenPacket open) {
            if (!listening) {
                synchronized (ShadowMenus.class) {
                    if (!listening) {
                        listening = Nms.host().listenMenus();
                        if (!listening) {
                            Nms.host()
                                    .log(NmsHost.WARN, "Plugin menus get no clicks: the server passes no menu packets");
                        }
                    }
                }
            }
            ShadowInventories.opening(player);
            Nms.host().menuOpened(uuid);
            OPEN.put(uuid, open.getContainerId());
            Nms.ticking();
        } else if (packet instanceof ClientboundContainerClosePacket close) {
            OPEN.remove(uuid, close.getContainerId());
        }
    }

    /**
     * A serverbound menu packet of a player (any thread, the body as the server received it):
     * true when it belongs to the plugin menu the player sees; it then runs here at the next
     * tick, and the server must not handle it.
     */
    static boolean received(UUID player, byte[] body) {
        Integer open = OPEN.get(player);
        if (open == null) {
            return false;
        }
        Packet<?> packet;
        try {
            packet = Nms.serverbound().codec().decode(Unpooled.wrappedBuffer(body));
        } catch (RuntimeException e) {
            return false;
        }
        int id = open;
        boolean ours = switch (packet) {
            case ServerboundContainerClickPacket p -> p.containerId() == id;
            case ServerboundContainerClosePacket p -> p.getContainerId() == id && OPEN.remove(player, open);
            case ServerboundContainerButtonClickPacket p -> p.containerId() == id;
            case ServerboundPlaceRecipePacket p -> p.containerId() == id;
            case ServerboundContainerSlotStateChangedPacket p -> p.containerId() == id;
            case ServerboundRenameItemPacket p -> true;
            case ServerboundSelectTradePacket p -> true;
            case ServerboundSetBeaconPacket p -> true;
            case ServerboundSelectBundleItemPacket p -> true;
            default -> false;
        };
        if (ours) {
            PACKETS.add(new Object[] {player, packet});
        }
        return ours;
    }

    /** The tick's packets of plugin menus. */
    static void handlePackets() {
        for (Object[] e; (e = PACKETS.poll()) != null; ) {
            ServerPlayer p = Mirrors.player((UUID) e[0]);
            if (p != null) {
                ShadowInventories.settleAll();
                handle(p, (Packet<?>) e[1]);
                ShadowInventories.syncAll();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void handle(ServerPlayer p, Packet<?> packet) {
        AbstractContainerMenu menu = p.containerMenu;
        if (packet instanceof ServerboundContainerClickPacket click) {
            if (menu.containerId != click.containerId() || p.isSpectator()) {
                menu.sendAllDataToRemote();
                return;
            }
            if (click.containerInput() != ContainerInput.QUICK_CRAFT
                    && !Nms.host()
                            .menuClick(
                                    p,
                                    menu,
                                    click.slotNum(),
                                    click.buttonNum(),
                                    click.containerInput().ordinal())) {
                menu.sendAllDataToRemote();
                return;
            }
        } else if (packet instanceof ServerboundContainerClosePacket) {
            if (menu == p.inventoryMenu) {
                return;
            }
            Nms.host().menuClose(p, menu);
            if (p.containerMenu != menu) {
                return;
            }
            dropOfDead(p, menu);
        }
        ShadowServer.handleNow(p.connection, (Packet<ServerGamePacketListener>) packet);
        if (packet instanceof ServerboundContainerClosePacket) {
            Nms.host().transferViewers(menu, p.inventoryMenu, Nms.host().bukkitEntity(p));
        }
    }

    /** The open menus send their changes; menus no longer valid close (as {@code ServerPlayer.tick}). */
    static void broadcast() {
        for (Map.Entry<UUID, Integer> e : OPEN.entrySet()) {
            ServerPlayer p = Mirrors.player(e.getKey());
            AbstractContainerMenu menu = p == null ? null : p.containerMenu;
            if (menu == null || menu == p.inventoryMenu || menu.containerId != e.getValue()) {
                OPEN.remove(e.getKey(), e.getValue());
                continue;
            }
            menu.broadcastChanges();
            // Paper: a menu that does not check the player's reach (checkReachable) stays valid.
            if (Boolean.TRUE.equals(Fields.get(menu, AbstractContainerMenu.class, "checkReachable"))
                    && !menu.stillValid(p)) {
                close(p.getUUID());
            }
        }
    }

    /** The plugin menu a player sees; null for none. */
    static AbstractContainerMenu menu(UUID player) {
        Integer open = OPEN.get(player);
        ServerPlayer p = open == null ? null : Mirrors.byUuid(player) instanceof ServerPlayer sp ? sp : null;
        return p != null && p.containerMenu != p.inventoryMenu && p.containerMenu.containerId == open
                ? p.containerMenu
                : null;
    }

    /** Closes the plugin menu a player sees (Bukkit's {@code closeInventory}); false when none is open. */
    static boolean close(UUID player) {
        AbstractContainerMenu menu = menu(player);
        if (menu == null) {
            return false;
        }
        ServerPlayer p = (ServerPlayer) Mirrors.byUuid(player);
        Nms.host().menuClose(p, menu);
        if (p.containerMenu == menu) {
            dropOfDead(p, menu);
            p.closeContainer();
            Nms.host().transferViewers(menu, p.inventoryMenu, Nms.host().bukkitEntity(p));
        }
        OPEN.remove(player);
        ShadowInventories.syncAll();
        return true;
    }

    /**
     * A dead player's inventory dropped already and is empty after the respawn: the stack on the
     * cursor drops too, as Paper closes the menu at the death.
     */
    private static void dropOfDead(ServerPlayer p, AbstractContainerMenu menu) {
        ItemStack carried = menu.getCarried();
        // Soulshale's health: the mirror learns of a death of this tick later.
        if (!carried.isEmpty()
                && Nms.host().bukkitEntity(p) instanceof org.bukkit.entity.Player player
                && player.getHealth() <= 0) {
            menu.setCarried(ItemStack.EMPTY);
            p.drop(carried, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    /** The server opens a menu of its own for a player: the plugin menu ends without a packet (the new screen replaces it). */
    static void drop(UUID player) {
        AbstractContainerMenu menu = menu(player);
        OPEN.remove(player);
        if (menu != null) {
            ServerPlayer p = (ServerPlayer) Mirrors.byUuid(player);
            dropOfDead(p, menu);
            p.doCloseContainer();
            Nms.host().transferViewers(menu, p.inventoryMenu, Nms.host().bukkitEntity(p));
            ShadowInventories.syncAll();
        }
    }

    /** A player left. */
    static void quit(UUID player) {
        OPEN.remove(player);
    }
}
