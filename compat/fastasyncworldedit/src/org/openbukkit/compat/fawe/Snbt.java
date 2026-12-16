// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.fawe;

import java.util.ArrayList;
import java.util.List;
import org.enginehub.linbus.tree.LinByteArrayTag;
import org.enginehub.linbus.tree.LinByteTag;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinDoubleTag;
import org.enginehub.linbus.tree.LinFloatTag;
import org.enginehub.linbus.tree.LinIntArrayTag;
import org.enginehub.linbus.tree.LinIntTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinLongArrayTag;
import org.enginehub.linbus.tree.LinLongTag;
import org.enginehub.linbus.tree.LinShortTag;
import org.enginehub.linbus.tree.LinStringTag;
import org.enginehub.linbus.tree.LinTag;
import org.enginehub.linbus.tree.LinTagType;

/**
 * Reads the server's SNBT (entity and block entity data) into linbus tags. FAWE's bundled SNBT
 * reader refuses empty lists and compounds, which entity data is full of.
 */
final class Snbt {
    private final String s;
    private int at;

    private Snbt(String s) {
        this.s = s;
    }

    /** The compound of {@code text}; null when it is no valid SNBT compound. */
    static LinCompoundTag compound(String text) {
        try {
            Snbt p = new Snbt(text);
            LinTag<?> tag = p.value();
            p.skip();
            return p.at == text.length() && tag instanceof LinCompoundTag c ? c : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void skip() {
        while (at < s.length() && Character.isWhitespace(s.charAt(at))) {
            at++;
        }
    }

    private char peek() {
        skip();
        if (at >= s.length()) {
            throw new IllegalArgumentException("end of SNBT");
        }
        return s.charAt(at);
    }

    private void expect(char c) {
        if (peek() != c) {
            throw new IllegalArgumentException("expected " + c + " at " + at);
        }
        at++;
    }

    private LinTag<?> value() {
        char c = peek();
        if (c == '{') {
            return compoundValue();
        }
        if (c == '[') {
            return listValue();
        }
        if (c == '"' || c == '\'') {
            return LinStringTag.of(quoted());
        }
        return scalar(unquoted());
    }

    private LinCompoundTag compoundValue() {
        expect('{');
        LinCompoundTag.Builder b = LinCompoundTag.builder();
        if (peek() == '}') {
            at++;
            return b.build();
        }
        while (true) {
            char c = peek();
            String key = c == '"' || c == '\'' ? quoted() : unquoted();
            expect(':');
            b.put(key, value());
            if (peek() == ',') {
                at++;
                continue;
            }
            expect('}');
            return b.build();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private LinTag<?> listValue() {
        expect('[');
        if (at + 1 < s.length() && s.charAt(at + 1) == ';') {
            char type = s.charAt(at);
            at += 2;
            List<String> items = new ArrayList<>();
            if (peek() != ']') {
                while (true) {
                    items.add(unquoted());
                    if (peek() == ',') {
                        at++;
                        continue;
                    }
                    break;
                }
            }
            expect(']');
            switch (type) {
                case 'B' -> {
                    byte[] v = new byte[items.size()];
                    for (int i = 0; i < v.length; i++) {
                        v[i] = Byte.parseByte(strip(items.get(i)));
                    }
                    return LinByteArrayTag.of(v);
                }
                case 'I' -> {
                    int[] v = new int[items.size()];
                    for (int i = 0; i < v.length; i++) {
                        v[i] = Integer.parseInt(items.get(i));
                    }
                    return LinIntArrayTag.of(v);
                }
                case 'L' -> {
                    long[] v = new long[items.size()];
                    for (int i = 0; i < v.length; i++) {
                        v[i] = Long.parseLong(strip(items.get(i)));
                    }
                    return LinLongArrayTag.of(v);
                }
                default -> throw new IllegalArgumentException("array type " + type);
            }
        }
        List<LinTag<?>> items = new ArrayList<>();
        if (peek() != ']') {
            while (true) {
                items.add(value());
                if (peek() == ',') {
                    at++;
                    continue;
                }
                break;
            }
        }
        expect(']');
        if (items.isEmpty()) {
            return LinListTag.empty(LinTagType.endTag());
        }
        LinListTag.Builder builder =
                LinListTag.builder((LinTagType) items.get(0).type());
        for (LinTag<?> item : items) {
            builder.add(item);
        }
        return builder.build();
    }

    private static String strip(String number) {
        char last = number.charAt(number.length() - 1);
        return Character.isLetter(last) ? number.substring(0, number.length() - 1) : number;
    }

    private String quoted() {
        char q = s.charAt(at++);
        StringBuilder b = new StringBuilder();
        while (true) {
            char c = s.charAt(at++);
            if (c == q) {
                return b.toString();
            }
            if (c == '\\') {
                c = s.charAt(at++);
                switch (c) {
                    case 'n' -> b.append('\n');
                    case 't' -> b.append('\t');
                    case 'r' -> b.append('\r');
                    case 'b' -> b.append('\b');
                    case 'f' -> b.append('\f');
                    case 's' -> b.append(' ');
                    case 'u' -> {
                        b.append((char) Integer.parseInt(s.substring(at, at + 4), 16));
                        at += 4;
                    }
                    default -> b.append(c);
                }
                continue;
            }
            b.append(c);
        }
    }

    private String unquoted() {
        skip();
        int start = at;
        while (at < s.length()) {
            char c = s.charAt(at);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == '+') {
                at++;
            } else {
                break;
            }
        }
        if (start == at) {
            throw new IllegalArgumentException("unexpected " + s.charAt(at) + " at " + at);
        }
        return s.substring(start, at);
    }

    private static LinTag<?> scalar(String t) {
        if (t.equalsIgnoreCase("true")) {
            return LinByteTag.of((byte) 1);
        }
        if (t.equalsIgnoreCase("false")) {
            return LinByteTag.of((byte) 0);
        }
        char last = Character.toLowerCase(t.charAt(t.length() - 1));
        String body = t.substring(0, t.length() - 1);
        try {
            switch (last) {
                case 'b':
                    return LinByteTag.of(Byte.parseByte(body));
                case 's':
                    return LinShortTag.of(Short.parseShort(body));
                case 'l':
                    return LinLongTag.of(Long.parseLong(body));
                case 'f':
                    return LinFloatTag.of(Float.parseFloat(body));
                case 'd':
                    return LinDoubleTag.of(Double.parseDouble(body));
                default:
                    break;
            }
            if (t.matches("[-+]?\\d+")) {
                return LinIntTag.of(Integer.parseInt(t));
            }
            return LinDoubleTag.of(Double.parseDouble(t));
        } catch (NumberFormatException e) {
            return LinStringTag.of(t);
        }
    }
}
