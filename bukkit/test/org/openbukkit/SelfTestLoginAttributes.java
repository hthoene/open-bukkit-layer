// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;

/**
 * The player of the login events takes attribute modifiers, the health they allow and statistics,
 * as Paper's.
 */
final class SelfTestLoginAttributes {
    private SelfTestLoginAttributes() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private static AttributeModifier modifier(String key, double amount, AttributeModifier.Operation operation) {
        return new AttributeModifier(new NamespacedKey("test", key), amount, operation, EquipmentSlotGroup.ANY);
    }

    static void run() {
        UUID id = UUID.randomUUID();
        try {
            VPlayer p = Layer.server.pending(id, "Alex");
            var health = p.getAttribute(Attribute.MAX_HEALTH);
            health.addModifier(modifier("half", 0.5, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            health.addModifier(modifier("ten", 10, AttributeModifier.Operation.ADD_NUMBER));
            check(health.getValue() == 45, "the maximum with its modifiers is 45, not " + health.getValue());
            health.setBaseValue(30);
            check(health.getValue() == 60, "a new base keeps the modifiers: 60, not " + health.getValue());
            p.setHealth(55);
            check(p.getHealth() == 55, "the health goes up to the new maximum");
            health.removeModifier(new NamespacedKey("test", "half"));
            check(p.getHealth() == 40, "the health is at most the maximum: 40, not " + p.getHealth());
            p.incrementStatistic(Statistic.JUMP, 5);
            p.decrementStatistic(Statistic.JUMP, 2);
            check(p.getStatistic(Statistic.JUMP) == 3, "the statistic counts from the saved value");
        } finally {
            Layer.server.dropPending(id);
        }
    }
}
