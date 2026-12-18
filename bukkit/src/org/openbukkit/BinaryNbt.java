// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads and writes Vanilla's binary NBT (uncompressed, a named root compound) as the values {@link Snbt} uses. */
final class BinaryNbt {
    private BinaryNbt() {}

    /** The root compound; empty for no bytes. */
    static Map<String, Object> read(byte[] bytes) {
        return read(bytes, true);
    }

    /** Network compounds omit the root name. */
    static Map<String, Object> read(byte[] bytes, boolean named) {
        if (bytes == null || bytes.length == 0) {
            return new LinkedHashMap<>();
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readByte() != 10) {
                throw new IllegalArgumentException("The NBT root is not a compound");
            }
            if (named) in.readUTF();
            return compound(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A root compound as {@code NbtIo.read} reads it: an {@link java.io.EOFException} for too
     * few bytes, an {@link IOException} for a root that is no compound or a broken tag.
     */
    static Map<String, Object> readRoot(byte[] bytes) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            // as Vanilla's NbtIo.read: the root's name and payload first, then its type
            byte type = in.readByte();
            if (type != 0) {
                in.readUTF();
                if (type == 10) {
                    return compound(in);
                }
                value(in, type);
            }
            throw new IOException("Root tag must be a named compound tag");
        } catch (IllegalArgumentException | NegativeArraySizeException e) {
            throw new IOException(e);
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
                    Object item = value(in, element);
                    l.add(item instanceof Map<?, ?> m && listWrapper(m) ? m.get("") : item);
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

    /** A network tag (its type, then its value, no name; Vanilla's optional tag): null for none. */
    static Object readNetwork(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes[0] == 0) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            return value(in, in.readByte());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Any value as a network tag: its type, then its value, no name. */
    static byte[] writeNetwork(Object tag) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(type(tag));
            writeValue(out, tag);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** The root compound as binary NBT (an unnamed root). */
    static byte[] write(Map<String, Object> root) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(10);
            out.writeUTF("");
            writeCompound(out, root);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static byte type(Object v) {
        return switch (v) {
            case Byte b -> 1;
            case Boolean b -> 1;
            case Short sh -> 2;
            case Integer i -> 3;
            case Long l -> 4;
            case Float f -> 5;
            case Double d -> 6;
            case byte[] a -> 7;
            case String str -> 8;
            case List<?> l -> 9;
            case Map<?, ?> m -> 10;
            case int[] a -> 11;
            case long[] a -> 12;
            default ->
                throw new IllegalArgumentException(
                        "No NBT value: " + v.getClass().getName());
        };
    }

    private static boolean listWrapper(Map<?, ?> m) {
        return m.size() == 1 && m.containsKey("");
    }

    private static byte elementType(List<?> list) {
        if (list.isEmpty()) return 0;
        byte first = type(list.getFirst());
        if (first != 10) {
            for (Object item : list) {
                if (type(item) != first) return 10;
            }
        }
        return first;
    }

    @SuppressWarnings("unchecked")
    private static void writeCompound(DataOutputStream out, Map<String, Object> m) throws IOException {
        for (Map.Entry<String, Object> e : m.entrySet()) {
            if (e.getValue() == null) {
                continue;
            }
            out.writeByte(type(e.getValue()));
            out.writeUTF(e.getKey());
            writeValue(out, e.getValue());
        }
        out.writeByte(0);
    }

    @SuppressWarnings("unchecked")
    private static void writeValue(DataOutputStream out, Object v) throws IOException {
        switch (v) {
            case Byte b -> out.writeByte(b);
            case Boolean b -> out.writeByte(b ? 1 : 0);
            case Short sh -> out.writeShort(sh);
            case Integer i -> out.writeInt(i);
            case Long l -> out.writeLong(l);
            case Float f -> out.writeFloat(f);
            case Double d -> out.writeDouble(d);
            case byte[] a -> {
                out.writeInt(a.length);
                out.write(a);
            }
            case String str -> out.writeUTF(str);
            case List<?> l -> {
                byte element = elementType(l);
                out.writeByte(element);
                out.writeInt(l.size());
                for (Object o : l) {
                    // Mixed lists use compounds. Escape actual wrapper-shaped compounds once too.
                    if (element == 10 && (!(o instanceof Map<?, ?> m) || listWrapper(m))) {
                        writeCompound(out, Map.of("", o));
                    } else {
                        writeValue(out, o);
                    }
                }
            }
            case Map<?, ?> m -> writeCompound(out, (Map<String, Object>) m);
            case int[] a -> {
                out.writeInt(a.length);
                for (int i : a) {
                    out.writeInt(i);
                }
            }
            case long[] a -> {
                out.writeInt(a.length);
                for (long l : a) {
                    out.writeLong(l);
                }
            }
            default ->
                throw new IllegalArgumentException(
                        "No NBT value: " + v.getClass().getName());
        }
    }
}
