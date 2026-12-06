// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.protocollib;

/**
 * The action of a {@code player_command} packet (ProtocolLib's {@code ENTITY_ACTION}), named as
 * the constants of Vanilla's {@code ServerboundPlayerCommandPacket.Action}, in their wire order.
 */
public enum PlayerCommand {
    STOP_SLEEPING,
    START_SPRINTING,
    STOP_SPRINTING,
    START_RIDING_JUMP,
    STOP_RIDING_JUMP,
    OPEN_INVENTORY,
    START_FALL_FLYING
}
