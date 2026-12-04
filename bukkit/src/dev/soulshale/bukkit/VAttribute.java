// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import java.lang.invoke.MethodHandle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;

/**
 * An attribute of a living entity, read from and written to the server: base, value and its
 * modifiers (as {@code /attribute} does).
 */
public abstract class VAttribute implements AttributeInstance {
    private static final MethodHandle NEW = Impl.constructor(VAttribute.class, VEntity.class, Attribute.class);

    private final VEntity entity;
    private final Attribute attribute;

    protected VAttribute(VEntity entity, Attribute attribute) {
        this.entity = entity;
        this.attribute = attribute;
    }

    static AttributeInstance create(VEntity entity, Attribute attribute) {
        try {
            return (VAttribute) NEW.invokeExact(entity, attribute);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    public Attribute getAttribute() {
        return attribute;
    }

    @Override
    public double getBaseValue() {
        return entity.attribute(attribute)[0];
    }

    @Override
    public void setBaseValue(double value) {
        entity.setAttributeBase(attribute, value);
    }

    @Override
    public double getValue() {
        return entity.attribute(attribute)[1];
    }

    private static int operation(AttributeModifier.Operation op) {
        return switch (op) {
            case ADD_NUMBER -> Abi.attribute_op.ADD_VALUE;
            case ADD_SCALAR -> Abi.attribute_op.ADD_MULTIPLIED_BASE;
            case MULTIPLY_SCALAR_1 -> Abi.attribute_op.ADD_MULTIPLIED_TOTAL;
        };
    }

    /** The entity's own modifiers, then for a player those of its equipment (any slot). */
    @Override
    public java.util.Collection<AttributeModifier> getModifiers() {
        java.util.List<AttributeModifier> out = new java.util.ArrayList<>();
        for (var e : com.google.gson.JsonParser.parseString(entity.attributeModifiers(attribute)).getAsJsonArray()) {
            var o = e.getAsJsonObject();
            org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString(o.get("id").getAsString());
            if (key == null) {
                continue;
            }
            AttributeModifier.Operation op = switch (o.get("operation").getAsInt()) {
                case Abi.attribute_op.ADD_MULTIPLIED_BASE -> AttributeModifier.Operation.ADD_SCALAR;
                case Abi.attribute_op.ADD_MULTIPLIED_TOTAL -> AttributeModifier.Operation.MULTIPLY_SCALAR_1;
                default -> AttributeModifier.Operation.ADD_NUMBER;
            };
            out.add(new AttributeModifier(key, o.get("amount").getAsDouble(), op, org.bukkit.inventory.EquipmentSlotGroup.ANY));
        }
        return out;
    }

    @Override
    public AttributeModifier getModifier(net.kyori.adventure.key.Key key) {
        for (AttributeModifier m : getModifiers()) {
            if (m.getKey().asString().equals(key.asString())) {
                return m;
            }
        }
        return null;
    }

    @Override
    public void addModifier(AttributeModifier modifier) {
        entity.attributeModifier(attribute, modifier.getKey(), modifier.getAmount(), operation(modifier.getOperation()), true);
    }

    @Override
    public void addTransientModifier(AttributeModifier modifier) {
        addModifier(modifier);
    }

    @Override
    public void removeModifier(AttributeModifier modifier) {
        entity.attributeModifier(attribute, modifier.getKey(), 0, 0, false);
    }

    /** Paper's key of a modifier known by UUID (the old API): {@code minecraft:<uuid>}. */
    private static org.bukkit.NamespacedKey key(java.util.UUID uuid) {
        return org.bukkit.NamespacedKey.minecraft(uuid.toString());
    }

    @Override
    public AttributeModifier getModifier(java.util.UUID uuid) {
        return getModifier(key(uuid));
    }

    @Override
    public void removeModifier(java.util.UUID uuid) {
        removeModifier(key(uuid));
    }

    @Override
    public void removeModifier(net.kyori.adventure.key.Key key) {
        entity.attributeModifier(attribute, new org.bukkit.NamespacedKey(key.namespace(), key.value()), 0, 0, false);
    }
}
