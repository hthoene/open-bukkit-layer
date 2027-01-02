// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

import java.util.Objects;
import org.bukkit.util.Vector;

/**
 * What a player did to an entity in one packet, as Minecraft had it before attacks got their own
 * packet: no packet of this version holds one.
 */
public class WrappedEnumEntityUseAction extends AbstractWrapper implements ClonableWrapper {
    private static final WrappedEnumEntityUseAction ATTACK =
            new WrappedEnumEntityUseAction(EnumWrappers.EntityUseAction.ATTACK, null, null);

    private final EnumWrappers.EntityUseAction action;
    private EnumWrappers.Hand hand;
    private Vector position;

    private WrappedEnumEntityUseAction(EnumWrappers.EntityUseAction action, EnumWrappers.Hand hand, Vector position) {
        super(WrappedEnumEntityUseAction.class);
        this.action = action;
        this.hand = hand;
        this.position = position;
        this.handle = this;
    }

    public static WrappedEnumEntityUseAction fromHandle(Object handle) {
        return (WrappedEnumEntityUseAction) handle;
    }

    public static WrappedEnumEntityUseAction attack() {
        return ATTACK;
    }

    public static WrappedEnumEntityUseAction interact(EnumWrappers.Hand hand) {
        return new WrappedEnumEntityUseAction(EnumWrappers.EntityUseAction.INTERACT, hand, null);
    }

    public static WrappedEnumEntityUseAction interactAt(EnumWrappers.Hand hand, Vector vector) {
        return new WrappedEnumEntityUseAction(EnumWrappers.EntityUseAction.INTERACT_AT, hand, vector);
    }

    public EnumWrappers.EntityUseAction getAction() {
        return action;
    }

    public EnumWrappers.Hand getHand() {
        return require(hand, "hand");
    }

    public void setHand(EnumWrappers.Hand hand) {
        require(this.hand, "hand");
        this.hand = hand;
    }

    public Vector getPosition() {
        return require(position, "position");
    }

    public void setPosition(Vector position) {
        require(this.position, "position");
        this.position = position;
    }

    private <V> V require(V value, String what) {
        if (value == null) {
            throw new IllegalArgumentException(action + " has no " + what);
        }
        return value;
    }

    @Override
    public WrappedEnumEntityUseAction deepClone() {
        return this == ATTACK
                ? this
                : new WrappedEnumEntityUseAction(action, hand, position == null ? null : position.clone());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WrappedEnumEntityUseAction a
                && a.action == action
                && a.hand == hand
                && Objects.equals(a.position, position);
    }

    @Override
    public int hashCode() {
        return Objects.hash(action, hand, position);
    }

    @Override
    public String toString() {
        return "WrappedEnumEntityUseAction[action=" + action + ", hand=" + hand + ", position=" + position + "]";
    }
}
