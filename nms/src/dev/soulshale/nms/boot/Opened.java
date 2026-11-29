// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms.boot;

/**
 * Makes a class and all its fields public, in place in the class file (no parsing into a model:
 * it runs for every Mojang class NMS mode loads). Spigot and Paper widen the access of many of
 * Mojang's fields and nested classes, and plugins built against them read those fields directly
 * ({@code Biome.climateSettings}, {@code SimpleContainer.items}); here every one is open, so any
 * such access links. Methods keep their access: a private method made public could start to be
 * overridden. {@code final} stays as it is.
 */
final class Opened {
    private Opened() {}

    private static final int PUBLIC = 0x0001;
    private static final int PRIVATE = 0x0002;
    private static final int PROTECTED = 0x0004;

    /** The class file with the class and its fields public; the input unchanged when it does not parse. */
    static byte[] open(byte[] in) {
        byte[] b = in.clone();
        try {
            int i = 8;
            int count = u2(b, i);
            i += 2;
            for (int n = 1; n < count; n++) {
                int tag = b[i] & 0xff;
                switch (tag) {
                    case 1 -> i += 3 + u2(b, i + 1);
                    case 3, 4, 9, 10, 11, 12, 17, 18 -> i += 5;
                    case 5, 6 -> {
                        i += 9;
                        n++;
                    }
                    case 7, 8, 16, 19, 20 -> i += 3;
                    case 15 -> i += 4;
                    default -> {
                        return in;
                    }
                }
            }
            widen(b, i);
            i += 6;
            i += 2 + 2 * u2(b, i);
            int fields = u2(b, i);
            i += 2;
            for (int f = 0; f < fields; f++) {
                widen(b, i);
                i += 6;
                int attributes = u2(b, i);
                i += 2;
                for (int a = 0; a < attributes; a++) {
                    i += 6 + ((u2(b, i + 2) << 16) | u2(b, i + 4));
                }
            }
            return b;
        } catch (ArrayIndexOutOfBoundsException e) {
            return in;
        }
    }

    private static int u2(byte[] b, int i) {
        return ((b[i] & 0xff) << 8) | (b[i + 1] & 0xff);
    }

    private static void widen(byte[] b, int i) {
        int flags = (u2(b, i) & ~(PRIVATE | PROTECTED)) | PUBLIC;
        b[i] = (byte) (flags >> 8);
        b[i + 1] = (byte) flags;
    }
}
