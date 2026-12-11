// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms.boot;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Makes a class, its fields and its methods public, in place in the class file (no parsing into a
 * model: it runs for every Mojang class NMS mode loads). Spigot and Paper widen the access of many
 * of Mojang's members, and plugins built against them use those members directly
 * ({@code Biome.climateSettings}, {@code Entity.setRot}); here every one is open, so any such
 * access links. {@code final} stays as it is.
 *
 * <p>Widening must not change which method runs. Protected members already take part in
 * overriding, so only private and package-private instance methods need care: once public, a
 * subclass method with the same name and descriptor would override them. A private method of a
 * subclass that would override a widened method of a superclass therefore stays private (Vanilla
 * 26.3 has one: {@code WitherBoss.rotlerp} and {@code Mob.rotlerp}). Synthetic methods (lambda
 * bodies, whose names repeat across classes) and the private methods of interfaces (they would
 * become default methods) keep their access as well; plugins do not call them.
 *
 * <p>The fields of {@link #KEEP_FIELDS} keep their access: plugins find them by it (SCore takes
 * the first private {@code List} of {@code ServerConnectionListener} as its channels; Iris finds
 * the structure piece fields it moves by their exact modifiers and refuses widened ones).
 */
final class Opened {
    private static final int PUBLIC = 0x0001;
    private static final int PRIVATE = 0x0002;
    private static final int PROTECTED = 0x0004;
    private static final int STATIC = 0x0008;
    private static final int INTERFACE = 0x0200;
    private static final int SYNTHETIC = 0x1000;
    /**
     * Fields that stay as they are (Paper does not open them either), by class: all of the class's
     * (an empty set) or the named ones.
     */
    private static final Map<String, Set<String>> KEEP_FIELDS = Map.of(
            "net/minecraft/server/network/ServerConnectionListener",
            Set.of(),
            "net/minecraft/world/level/levelgen/structure/ScatteredFeaturePiece",
            Set.of("heightPosition"),
            "net/minecraft/world/level/levelgen/structure/structures/OceanMonumentPieces$MonumentBuilding",
            Set.of("childPieces"),
            "net/minecraft/world/level/levelgen/structure/pools/SinglePoolElement",
            Set.of("template"));

    /**
     * Per class: its superclass, its package and the instance methods it widens (name and
     * descriptor, mapped to whether the method was private), plus those it keeps private.
     */
    private record Info(String superName, String pkg, Map<String, Boolean> widened, Set<String> kept) {}

    private final Function<String, byte[]> classes;
    private final Map<String, Info> infos = new ConcurrentHashMap<>();

    /** @param classes the unchanged class file of a class by internal name; null when there is none */
    Opened(Function<String, byte[]> classes) {
        this.classes = classes;
    }

    /** The class file with the class and its members public; the input unchanged when it does not parse. */
    byte[] open(String self, byte[] in) {
        byte[] b = in.clone();
        try {
            Layout l = Layout.of(b);
            if (l == null) {
                return in;
            }
            Info info = info(self, l);
            widen(b, l.access);
            Set<String> keep = KEEP_FIELDS.get(self);
            if (keep == null || !keep.isEmpty()) {
                for (int f : l.fields) {
                    if (keep == null || !keep.contains(l.utf8(u2(b, f + 2)))) {
                        widen(b, f);
                    }
                }
            }
            boolean iface = (u2(b, l.access) & INTERFACE) != 0;
            for (int m : l.methods) {
                int flags = u2(b, m);
                String name = l.utf8(u2(b, m + 2));
                if (name.equals("<clinit>")) {
                    continue;
                }
                if ((flags & (PRIVATE | STATIC)) == PRIVATE
                        && (iface || (flags & SYNTHETIC) != 0 || info.kept.contains(name + l.utf8(u2(b, m + 4))))) {
                    continue;
                }
                widen(b, m);
            }
            return b;
        } catch (ArrayIndexOutOfBoundsException e) {
            return in;
        }
    }

    private Info info(String name, Layout l) {
        Info info = infos.get(name);
        if (info == null) {
            info = analyse(name, l);
            Info prior = infos.putIfAbsent(name, info);
            if (prior != null) {
                info = prior;
            }
        }
        return info;
    }

    /** The info of an ancestor, read from its class file; null outside {@code net.minecraft}. */
    private Info info(String name) {
        if (name == null || !name.startsWith("net/minecraft/")) {
            return null;
        }
        Info info = infos.get(name);
        if (info != null) {
            return info;
        }
        byte[] b = classes.apply(name);
        if (b == null) {
            return null;
        }
        try {
            Layout l = Layout.of(b);
            return l == null ? null : info(name, l);
        } catch (ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    private Info analyse(String self, Layout l) {
        byte[] b = l.b;
        int slash = self.lastIndexOf('/');
        String pkg = slash < 0 ? "" : self.substring(0, slash);
        Map<String, Boolean> widened = new HashMap<>();
        Set<String> kept = new HashSet<>();
        if ((u2(b, l.access) & INTERFACE) == 0) {
            for (int m : l.methods) {
                int flags = u2(b, m);
                String name = l.utf8(u2(b, m + 2));
                if ((flags & (STATIC | SYNTHETIC)) != 0 || name.charAt(0) == '<') {
                    continue;
                }
                String sig = name + l.utf8(u2(b, m + 4));
                boolean overridesWidened = false;
                for (Info a = info(l.superName); a != null; a = info(a.superName)) {
                    Boolean wasPrivate = a.widened.get(sig);
                    if (wasPrivate != null) {
                        overridesWidened = wasPrivate || !a.pkg.equals(pkg);
                        break;
                    }
                }
                if ((flags & PRIVATE) != 0) {
                    if (overridesWidened) {
                        kept.add(sig);
                    } else {
                        widened.put(sig, true);
                    }
                } else if ((flags & (PUBLIC | PROTECTED)) == 0) {
                    widened.put(sig, false);
                }
            }
        }
        return new Info(l.superName, pkg, Map.copyOf(widened), Set.copyOf(kept));
    }

    /** Offsets into a class file: constant pool entries, class access flags, fields and methods. */
    private static final class Layout {
        final byte[] b;
        final int[] cp;
        final int access;
        final String superName;
        final int[] fields;
        final int[] methods;

        private Layout(byte[] b, int[] cp, int access, int[] fields, int[] methods) {
            this.b = b;
            this.cp = cp;
            this.access = access;
            this.fields = fields;
            this.methods = methods;
            int superClass = u2(b, access + 4);
            this.superName = superClass == 0 ? null : utf8(u2(b, cp[superClass] + 1));
        }

        /** The layout; null for an unknown constant pool tag. */
        static Layout of(byte[] b) {
            int count = u2(b, 8);
            int[] cp = new int[count];
            int i = 10;
            for (int n = 1; n < count; n++) {
                cp[n] = i;
                switch (b[i] & 0xff) {
                    case 1 -> i += 3 + u2(b, i + 1);
                    case 3, 4, 9, 10, 11, 12, 17, 18 -> i += 5;
                    case 5, 6 -> {
                        i += 9;
                        n++;
                    }
                    case 7, 8, 16, 19, 20 -> i += 3;
                    case 15 -> i += 4;
                    default -> {
                        return null;
                    }
                }
            }
            int access = i;
            i += 6;
            i += 2 + 2 * u2(b, i);
            int[] fields = new int[u2(b, i)];
            i = members(b, i + 2, fields);
            int[] methods = new int[u2(b, i)];
            members(b, i + 2, methods);
            return new Layout(b, cp, access, fields, methods);
        }

        /** Fills {@code at} with the offsets of the members from {@code i}; the offset after them. */
        private static int members(byte[] b, int i, int[] at) {
            for (int n = 0; n < at.length; n++) {
                at[n] = i;
                int attributes = u2(b, i + 6);
                i += 8;
                for (int a = 0; a < attributes; a++) {
                    i += 6 + ((u2(b, i + 2) << 16) | u2(b, i + 4));
                }
            }
            return i;
        }

        String utf8(int index) {
            int at = cp[index];
            return new String(b, at + 3, u2(b, at + 1), StandardCharsets.UTF_8);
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
