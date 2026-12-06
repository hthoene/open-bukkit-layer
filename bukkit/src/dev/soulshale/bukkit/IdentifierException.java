// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

/** A text that is no resource identifier where the server parses one (Paper's answer to such a sound name). */
public final class IdentifierException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    IdentifierException(String message) {
        super(message);
    }

    /** {@code text} when it is a valid identifier ({@code namespace:path}, the namespace optional). */
    static String check(String text) {
        int colon = text.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : text.substring(0, colon);
        String path = colon < 0 ? text : text.substring(colon + 1);
        for (int i = 0; i < namespace.length(); i++) {
            if (!valid(namespace.charAt(i), false)) {
                throw new IdentifierException("Non [a-z0-9_.-] character in namespace of location: " + text);
            }
        }
        for (int i = 0; i < path.length(); i++) {
            if (!valid(path.charAt(i), true)) {
                throw new IdentifierException("Non [a-z0-9/._-] character in path of location: " + text);
            }
        }
        return text;
    }

    private static boolean valid(char c, boolean path) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '-' || path && c == '/';
    }
}
