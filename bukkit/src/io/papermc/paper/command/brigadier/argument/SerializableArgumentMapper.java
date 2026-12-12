// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.command.brigadier.argument;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;

/**
 * Paper's server class that turns argument types a client cannot read into ones it can: a
 * {@link CustomArgumentType} into its native type. Command libraries reach it when Minecraft's
 * classes are there (NMS mode) and pass their nodes through it before registering them. Every
 * other type is left as it is: the layer sends command trees itself and knows those types.
 */
public final class SerializableArgumentMapper {
    public SerializableArgumentMapper() {}

    /** Whether {@code type} is one that {@link #serializableOrThrow(ArgumentType)} replaces. */
    public static boolean canMapToSerializable(ArgumentType<?> type) {
        return type instanceof CustomArgumentType<?, ?>;
    }

    /** The native type behind custom types (through nested ones); any other type itself. */
    @SuppressWarnings("unchecked")
    public static <T> ArgumentType<T> serializableOrThrow(ArgumentType<T> type) {
        ArgumentType<?> at = type;
        for (int depth = 0; at instanceof CustomArgumentType<?, ?> custom; depth++) {
            at = custom.getNativeType();
            if (at == null || depth > 64) {
                throw new IllegalArgumentException("Argument type " + type + " has no serializable native type");
            }
        }
        return (ArgumentType<T>) at;
    }

    /** The node with its type replaced as {@link #serializableOrThrow(ArgumentType)} does, children kept. */
    public static <S, T> ArgumentCommandNode<S, T> serializableOrThrow(ArgumentCommandNode<S, T> node) {
        if (!canMapToSerializable(node.getType())) {
            return node;
        }
        ArgumentCommandNode<S, T> mapped = new ArgumentCommandNode<>(
                node.getName(),
                serializableOrThrow(node.getType()),
                node.getCommand(),
                node.getRequirement(),
                node.getRedirect(),
                node.getRedirectModifier(),
                node.isFork(),
                node.getCustomSuggestions());
        for (CommandNode<S> child : node.getChildren()) {
            mapped.addChild(child);
        }
        return mapped;
    }
}
