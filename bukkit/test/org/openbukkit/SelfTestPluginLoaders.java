// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.plugin.entrypoint.classloader.PaperPluginClassLoader;
import java.io.File;
import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.AccessFlag;
import java.lang.reflect.Field;
import java.net.URLClassLoader;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * A plugin's class loader is Paper's class with Paper's fields (#1961): spark maps classes to
 * plugins through {@code PluginClassLoader.plugin} and {@code PaperPluginClassLoader.loadedJavaPlugin}
 * (its static setup failed without the latter), ViaVersion reads {@code description}, Iris swaps
 * {@code jar}, WorldGuard calls {@code loadClass0}.
 */
final class SelfTestPluginLoaders {
    private SelfTestPluginLoaders() {}

    private static final String MAIN = "loadertest.Main";

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok: " + what);
    }

    static void run() throws Exception {
        // the service classes a plugin needs, made as Layer.load makes them
        Impl.of(VBridge.class);
        Impl.of(VPluginLoader.class);
        File dir = java.nio.file.Files.createTempDirectory("plugin-loaders").toFile();
        File file = new File(dir, "LoaderTest.jar");
        writeJar(file);
        var description = new PluginDescriptionFile("LoaderTest", "1", MAIN);
        File data = new File(dir, "LoaderTest");

        Class<?> bukkitType = Class.forName("org.bukkit.plugin.java.PluginClassLoader");
        var bukkit = new org.bukkit.plugin.java.PluginClassLoader(
                Layer.class.getClassLoader(), description, data, file, null, new JarFile(file), null);
        try {
            JavaPlugin plugin = create(bukkit);
            check(
                    bukkitType.isInstance(bukkit)
                            && bukkit.getClass().getName().equals("org.bukkit.plugin.java.PluginClassLoader"),
                    "plugin loaders: a Bukkit plugin's loader is a PluginClassLoader");
            check(
                    read(bukkitType, "plugin", JavaPlugin.class, bukkit) == plugin && bukkit.getPlugin() == plugin,
                    "plugin loaders: PluginClassLoader.plugin is the plugin (spark, ParticleLib)");
            check(
                    read(bukkitType, "description", PluginDescriptionFile.class, bukkit) == description,
                    "plugin loaders: PluginClassLoader.description (ViaVersion)");
            check(
                    read(bukkitType, "jar", JarFile.class, bukkit) instanceof JarFile jar
                            && jar.getEntry(MAIN.replace('.', '/') + ".class") != null,
                    "plugin loaders: PluginClassLoader.jar is the plugin's jar (Iris)");
            var loadClass0 = bukkitType.getDeclaredMethod(
                    "loadClass0", String.class, boolean.class, boolean.class, boolean.class);
            loadClass0.setAccessible(true);
            check(
                    loadClass0.invoke(bukkit, MAIN, false, false, false) == plugin.getClass(),
                    "plugin loaders: PluginClassLoader.loadClass0 finds the plugin's classes (WorldGuard)");
            check(
                    SelfTest.refuses(() -> bukkit.initialize(plugin), IllegalArgumentException.class),
                    "plugin loaders: a plugin is initialized once");
        } finally {
            ((VPluginClassLoader) bukkit).discard(new Exception(), false);
        }

        var paper = new PaperPluginClassLoader(
                file,
                description,
                data,
                VPluginClassLoader.pluginLogger(description),
                Layer.class.getClassLoader(),
                new URLClassLoader(new java.net.URL[0], null));
        try {
            JavaPlugin plugin = create(paper);
            check(
                    !bukkitType.isInstance(paper)
                            && read(PaperPluginClassLoader.class, "loadedJavaPlugin", JavaPlugin.class, paper)
                                    == plugin,
                    "plugin loaders: PaperPluginClassLoader.loadedJavaPlugin is the plugin (spark)");
        } finally {
            ((VPluginClassLoader) paper).discard(new Exception(), true);
        }
    }

    private static JavaPlugin create(VPluginClassLoader loader) throws Exception {
        return Class.forName(MAIN, true, loader)
                .asSubclass(JavaPlugin.class)
                .getDeclaredConstructor()
                .newInstance();
    }

    /** A declared field as plugins read it: by name, with its type checked. */
    private static Object read(Class<?> owner, String name, Class<?> type, Object loader) throws Exception {
        Field f = owner.getDeclaredField(name);
        check(
                f.getType() == type,
                "plugin loaders: " + owner.getSimpleName() + "." + name + " is a " + type.getSimpleName());
        f.setAccessible(true);
        return f.get(loader);
    }

    /** A jar with only the main class: an empty JavaPlugin subclass. */
    private static void writeJar(File file) throws Exception {
        ClassDesc javaPlugin = ClassDesc.of(JavaPlugin.class.getName());
        byte[] main = ClassFile.of()
                .build(
                        ClassDesc.of(MAIN),
                        cls -> cls.withFlags(AccessFlag.PUBLIC, AccessFlag.SUPER)
                                .withSuperclass(javaPlugin)
                                .withMethodBody(
                                        ConstantDescs.INIT_NAME,
                                        MethodTypeDesc.of(ConstantDescs.CD_void),
                                        ClassFile.ACC_PUBLIC,
                                        code -> code.aload(0)
                                                .invokespecial(
                                                        javaPlugin,
                                                        ConstantDescs.INIT_NAME,
                                                        MethodTypeDesc.of(ConstantDescs.CD_void))
                                                .return_()));
        try (var out = new JarOutputStream(new java.io.FileOutputStream(file))) {
            out.putNextEntry(new JarEntry(MAIN.replace('.', '/') + ".class"));
            out.write(main);
            out.closeEntry();
        }
    }
}
