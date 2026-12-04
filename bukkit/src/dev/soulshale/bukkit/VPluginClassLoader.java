// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.classloader.ConfiguredPluginClassLoader;
import io.papermc.paper.plugin.provider.classloader.PluginClassLoaderGroup;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The class loader of one plugin jar: the API and the layer first, then the jar, then its
 * {@code libraries:}, then the classes of the other plugins (Bukkit's shared class lookup).
 */
public final class VPluginClassLoader extends URLClassLoader implements ConfiguredPluginClassLoader {
    static {
        ClassLoader.registerAsParallelCapable();
    }

    /** Every plugin's loader in load order. */
    static final List<VPluginClassLoader> ALL = new CopyOnWriteArrayList<>();

    private final PluginDescriptionFile description;
    private final File file;
    private final File dataFolder;
    private final Logger logger;
    private final ClassLoader libraries;
    private JavaPlugin plugin;
    /** Adapts the classes of a plugin built against an older API; null when it needs nothing. */
    private LegacyApi legacy;
    /** Built for 1.12 or older (no api-version): sees the legacy materials ({@link LegacyMaterialCalls}). */
    private boolean legacyMaterials;

    VPluginClassLoader(File file, PluginDescriptionFile description, File dataFolder, Logger logger, ClassLoader parent,
            ClassLoader libraries) throws java.net.MalformedURLException {
        super(description.getName(), new URL[] {file.toURI().toURL()}, parent);
        this.file = file;
        this.description = description;
        this.dataFolder = dataFolder;
        this.logger = logger;
        this.libraries = libraries;
        ALL.add(this);
    }

    /** Defines a class of the jar, with renamed API constants replaced ({@link LegacyNames}). */
    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String path = name.replace('.', '/') + ".class";
        URL url = compat != null ? compat.findResource(path) : null;
        if (url == null) {
            url = findResource(path);
        }
        if (url == null) {
            throw new ClassNotFoundException(name);
        }
        try {
            java.net.URLConnection connection = url.openConnection();
            byte[] bytes;
            URL source = url;
            java.security.CodeSigner[] signers = null;
            java.util.jar.Manifest manifest = null;
            // Signers and manifest are read before the stream closes: without URL caches
            // (URLConnection.setDefaultUseCaches(false)) closing it closes the jar file.
            try (java.io.InputStream in = connection.getInputStream()) {
                bytes = in.readAllBytes();
                if (connection instanceof java.net.JarURLConnection jar) {
                    source = jar.getJarFileURL();
                    signers = jar.getJarEntry().getCodeSigners();
                    manifest = jar.getManifest();
                }
            }
            int dot = name.lastIndexOf('.');
            if (dot > 0 && getDefinedPackage(name.substring(0, dot)) == null) {
                try {
                    if (manifest != null) {
                        definePackage(name.substring(0, dot), manifest, source);
                    } else {
                        definePackage(name.substring(0, dot), null, null, null, null, null, null, null);
                    }
                } catch (IllegalArgumentException e) {
                    // defined concurrently
                }
            }
            if (legacyMaterials) {
                bytes = LegacyMaterialCalls.rewrite(bytes, this);
            }
            bytes = LegacyNames.rewrite(bytes, getParent(), this);
            bytes = Detached.rewrite(bytes);
            if (legacy != null) {
                bytes = legacy.rewrite(name, bytes);
            }
            return defineClass(name, bytes, 0, bytes.length, new java.security.CodeSource(source, signers));
        } catch (java.io.IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    /** Adapts this plugin's classes to the current API when it is built against an older one. */
    void adaptToApi(String current) {
        if (description.getAPIVersion() == null) {
            // As Paper says it.
            logger.warning("Legacy plugin " + description.getFullName() + " does not specify an api-version.");
            legacyMaterials = true;
            LegacyMaterials.prepare();
        }
        if (LegacyApi.older(description.getAPIVersion(), current)) {
            legacy = LegacyApi.open(file, description, this);
        }
    }

    /**
     * The class file of an internal name as this plugin sees it (API and layer, jar, libraries,
     * other plugins), without loading the class; null when there is none.
     */
    java.io.InputStream classFile(String internalName) {
        String resource = internalName + ".class";
        try {
            URL url = getResource(resource);
            if (url == null && libraries != null) {
                url = libraries.getResource(resource);
            }
            for (int i = 0; url == null && i < ALL.size(); i++) {
                url = ALL.get(i).findResource(resource);
            }
            return url != null ? url.openStream() : null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Adds a library jar the layer provides for this plugin's adapter to its class path. */
    void addLibrary(URL jar) {
        addURL(jar);
    }

    /** Adds the layer's adapter jar for this plugin to its class path. */
    void addCompat(URL jar) {
        addURL(jar);
        compat = new URLClassLoader(new URL[] {jar}, null);
    }

    /**
     * The layer's adapter jar for this plugin ({@code compat/soulshale-compat-<plugin>.jar}), null without one:
     * its classes come first, also those the plugin has itself (a replacement for a class that
     * reaches into Paper's internals, as squaremap's chunk reader).
     */
    private URLClassLoader compat;

    @Override
    public PluginMeta getConfiguration() {
        return description;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        return loadClass(name, resolve, true, true);
    }

    @Override
    public Class<?> loadClass(String name, boolean resolve, boolean checkGlobal, boolean checkLibraries)
            throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                try {
                    c = getParent().loadClass(name);
                } catch (ClassNotFoundException e) {
                    // not an API or layer class
                }
            }
            if (c == null) {
                try {
                    c = findClass(name);
                } catch (ClassNotFoundException e) {
                    // not in this jar
                }
            }
            if (c == null && checkLibraries && libraries != null) {
                try {
                    c = libraries.loadClass(name);
                } catch (ClassNotFoundException e) {
                    // not in its libraries
                }
            }
            // Minecraft's names never come from another plugin: its stand-ins (markers, adapter
            // stubs) are for that plugin only.
            if (c == null && checkGlobal && !name.startsWith("net.minecraft.")) {
                for (VPluginClassLoader other : ALL) {
                    if (other == this) {
                        continue;
                    }
                    try {
                        c = other.loadClass(name, false, false, false);
                        break;
                    } catch (ClassNotFoundException e) {
                        // try the next plugin
                    }
                }
            }
            if (c == null && checkGlobal && !NmsMode.attached() && name.equals(MARKERS.get(description.getName()))) {
                c = marker(name);
            }
            if (c == null) {
                throw new ClassNotFoundException(name);
            }
            if (resolve) {
                resolveClass(c);
            }
            return c;
        }
    }

    /**
     * Plugins that probe for Minecraft's server class only to tell a server that runs plugins
     * using Minecraft's internals from one that cannot (EssentialsX's "cleanroom" check): Soulshale
     * can (NMS mode starts for such plugins), so without NMS mode the probing plugin, and only it,
     * finds an empty class of that name. With NMS mode the real class comes first.
     */
    private static final java.util.Map<String, String> MARKERS = java.util.Map.of(
            "Essentials", "net.minecraft.server.MinecraftServer");

    /** An empty public final class named {@code name}, defined in this loader. */
    private Class<?> marker(String name) {
        byte[] bytes = java.lang.classfile.ClassFile.of().build(java.lang.constant.ClassDesc.of(name),
                cls -> cls.withFlags(java.lang.reflect.AccessFlag.PUBLIC, java.lang.reflect.AccessFlag.FINAL,
                        java.lang.reflect.AccessFlag.SUPER));
        return defineClass(name, bytes, 0, bytes.length);
    }

    @Override
    public URL getResource(String name) {
        URL own = findResource(name);
        return own != null ? own : super.getResource(name);
    }

    @Override
    public java.util.Enumeration<URL> getResources(String name) throws java.io.IOException {
        return super.getResources(name);
    }

    @Override
    public void init(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.init(Layer.server, description, dataFolder, file, this, description, logger);
    }

    @Override
    public JavaPlugin getPlugin() {
        return plugin;
    }

    @Override
    public PluginClassLoaderGroup getGroup() {
        return null;
    }
}
