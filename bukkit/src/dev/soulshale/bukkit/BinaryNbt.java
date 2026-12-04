// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads Vanilla's binary NBT (uncompressed, a named root compound) into the values {@link Snbt} uses. */
final class BinaryNbt {
    private BinaryNbt() {}

    /** The root compound; empty for no bytes. */
    static Map<String, Object> read(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return new LinkedHashMap<>();
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readByte() != 10) {
                throw new IllegalArgumentException("The NBT root is not a compound");
            }
            in.readUTF();
            return compound(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, Object> compound(DataInputStream in) throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        for (byte type = in.readByte(); type != 0; type = in.readByte()) {
            String name = in.readUTF();
            out.put(name, value(in, type));
        }
        return out;
    }

    private static Object value(DataInputStream in, byte type) throws IOException {
        return switch (type) {
            case 1 -> in.readByte();
            case 2 -> in.readShort();
            case 3 -> in.readInt();
            case 4 -> in.readLong();
            case 5 -> in.readFloat();
            case 6 -> in.readDouble();
            case 7 -> {
                byte[] a = new byte[in.readInt()];
                in.readFully(a);
                yield a;
            }
            case 8 -> in.readUTF();
            case 9 -> {
                byte element = in.readByte();
                int n = in.readInt();
                List<Object> l = new ArrayList<>(Math.max(0, n));
                for (int i = 0; i < n; i++) {
                    l.add(value(in, element));
                }
                yield l;
            }
            case 10 -> compound(in);
            case 11 -> {
                int[] a = new int[in.readInt()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = in.readInt();
                }
                yield a;
            }
            case 12 -> {
                long[] a = new long[in.readInt()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = in.readLong();
                }
                yield a;
            }
            default -> throw new IllegalArgumentException("Unknown NBT tag type " + type);
        };
    }
}
