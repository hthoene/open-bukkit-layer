// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.boot;

import java.io.File;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Development tool: links a plugin's references to Minecraft's internals against NMS mode
 * (Mojang's classes with Paper's additions, the layer's CraftBukkit names), without a server.
 * Prints every class and member a plugin refers to that does not resolve.
 *
 * <p>{@code java -cp <bukkit test classes:bukkit classes> org.openbukkit.boot.NmsLinkCheck
 * <layer class path> <nms class path> <plugin.jar[=package,package]>...}
 */
public final class NmsLinkCheck {
    private NmsLinkCheck() {}

    /** Classes to skip, e.g. adapters for other Minecraft versions: {@code -Dexclude=<regex>}. */
    private static final java.util.regex.Pattern EXCLUDE = System.getProperty("exclude") == null
            ? null
            : java.util.regex.Pattern.compile(System.getProperty("exclude"));

    private static final List<String> INTERNAL = List.of(
            "net/minecraft/",
            "com/mojang/",
            "org/bukkit/craftbukkit/",
            "io/papermc/paper/adventure/",
            "io/papermc/paper/util/",
            "ca/spottedleaf/",
            "io/netty/");

    public static void main(String[] args) throws Exception {
        LayerLoader layer = new LayerLoader(urls(args[0]), ClassLoader.getPlatformClassLoader());
        Class<?> type = Class.forName(
                "org.openbukkit.nms.boot.MojangLoader", true, new java.net.URLClassLoader(urls(args[1]), layer.own()));
        ClassLoader mojang = (ClassLoader)
                type.getConstructor(URL[].class, ClassLoader.class).newInstance(urls(args[1]), layer.own());
        Method owns = type.getMethod("owns", String.class);
        layer.attach(mojang, name -> {
            try {
                return (boolean) owns.invoke(null, name);
            } catch (ReflectiveOperationException e) {
                return false;
            }
        });
        for (int i = 2; i < args.length; i++) {
            String[] spec = args[i].split("=", 2);
            List<String> packages = spec.length > 1 ? List.of(spec[1].split(",")) : List.of("");
            check(layer, new File(spec[0]), packages);
        }
    }

    private static URL[] urls(String path) throws Exception {
        List<URL> out = new ArrayList<>();
        for (String p : path.split(File.pathSeparator)) {
            if (!p.isEmpty()) {
                out.add(new File(p).toURI().toURL());
            }
        }
        return out.toArray(URL[]::new);
    }

    private static void check(ClassLoader loader, File jar, List<String> packages) throws Exception {
        Map<String, Set<String>> missing = new TreeMap<>();
        int refs = 0;
        try (JarFile file = new JarFile(jar)) {
            for (JarEntry e : Collections.list(file.entries())) {
                String name = e.getName();
                if (!name.endsWith(".class")
                        || packages.stream().noneMatch(name::startsWith)
                        || (EXCLUDE != null && EXCLUDE.matcher(name).find())) {
                    continue;
                }
                ClassModel model;
                try (InputStream in = file.getInputStream(e)) {
                    model = ClassFile.of().parse(in.readAllBytes());
                }
                String user = model.thisClass().asInternalName();
                for (PoolEntry entry : model.constantPool()) {
                    if (entry instanceof MemberRefEntry ref) {
                        String owner = ref.owner().asInternalName();
                        if (!internal(owner)) {
                            continue;
                        }
                        refs++;
                        String problem = resolve(loader, owner, ref);
                        if (problem != null) {
                            missing.computeIfAbsent(problem, k -> new java.util.TreeSet<>())
                                    .add(simple(user));
                        }
                    } else if (entry instanceof ClassEntry c) {
                        String owner = c.asInternalName();
                        if (owner.startsWith("[") || !internal(owner)) {
                            continue;
                        }
                        refs++;
                        if (load(loader, owner) == null) {
                            missing.computeIfAbsent("class " + owner, k -> new java.util.TreeSet<>())
                                    .add(simple(user));
                        }
                    }
                }
            }
        }
        System.out.printf("== %s %s: %d references, %d unresolved%n", jar.getName(), packages, refs, missing.size());
        missing.forEach((k, v) -> System.out.println("  " + k + "   <- "
                + String.join(", ", v.stream().limit(3).toList()) + (v.size() > 3 ? " +" + (v.size() - 3) : "")));
    }

    private static String simple(String internal) {
        return internal.substring(internal.lastIndexOf('/') + 1);
    }

    private static boolean internal(String owner) {
        return INTERNAL.stream().anyMatch(owner::startsWith) && !owner.startsWith("com/mojang/brigadier/");
    }

    private static Class<?> load(ClassLoader loader, String internal) {
        try {
            return Class.forName(internal.replace('/', '.'), false, loader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static String resolve(ClassLoader loader, String owner, MemberRefEntry ref) {
        Class<?> c = load(loader, owner);
        String member = ref.name().stringValue();
        String desc = ref.type().stringValue();
        if (c == null) {
            return "class " + owner;
        }
        boolean field = ref instanceof java.lang.classfile.constantpool.FieldRefEntry;
        try {
            Deque<Class<?>> todo = new ArrayDeque<>();
            Set<Class<?>> seen = new HashSet<>();
            todo.add(c);
            while (!todo.isEmpty()) {
                Class<?> k = todo.pop();
                if (!seen.add(k)) {
                    continue;
                }
                if (field) {
                    for (Field f : k.getDeclaredFields()) {
                        if (f.getName().equals(member)
                                && f.getType().descriptorString().equals(desc)) {
                            return null;
                        }
                    }
                } else if (member.equals("<init>")) {
                    for (Constructor<?> m : k.getDeclaredConstructors()) {
                        if (MethodType.methodType(void.class, m.getParameterTypes())
                                .descriptorString()
                                .equals(desc)) {
                            return null;
                        }
                    }
                    break;
                } else {
                    for (Method m : k.getDeclaredMethods()) {
                        if (m.getName().equals(member)
                                && MethodType.methodType(m.getReturnType(), m.getParameterTypes())
                                        .descriptorString()
                                        .equals(desc)) {
                            return null;
                        }
                    }
                }
                if (k.getSuperclass() != null) {
                    todo.add(k.getSuperclass());
                }
                todo.addAll(List.of(k.getInterfaces()));
            }
        } catch (LinkageError e) {
            return (field ? "field " : "method ") + owner + "." + member + desc + " (" + e + ")";
        }
        return (field ? "field " : "method ") + owner + "." + member + desc;
    }
}
