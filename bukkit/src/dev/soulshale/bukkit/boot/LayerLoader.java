// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.boot;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.function.Predicate;

/**
 * The class loader of the API layer: the layer's jar, the Paper API and its libraries. In NMS
 * mode it also hands out the classes of Mojang's loader ({@link #attach}): the packages that
 * loader owns go there directly, and a class the layer does not have is looked up there last
 * (Mojang's bundled libraries, as on Paper's class path). Without NMS mode it behaves like a
 * plain {@link URLClassLoader}.
 */
public final class LayerLoader extends URLClassLoader {
    static {
        ClassLoader.registerAsParallelCapable();
    }

    private volatile ClassLoader nms;
    private volatile Predicate<String> owned = name -> false;

    /** This loader without the hand-over to Mojang's loader: the parent Mojang's loader uses. */
    private final ClassLoader own = new ClassLoader("soulshale-bukkit-own", null) {
        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            return LayerLoader.this.loadOwn(name, resolve);
        }

        @Override
        public URL getResource(String name) {
            return LayerLoader.this.findResourceOwn(name);
        }
    };

    LayerLoader(URL[] urls, ClassLoader parent) {
        super("soulshale-bukkit", urls, parent);
    }

    /** The view of this loader for Mojang's loader (never hands classes back to it). */
    public ClassLoader own() {
        return own;
    }

    /** Hands the packages {@code owned} names over to {@code nms} from now on. */
    public void attach(ClassLoader nms, Predicate<String> owned) {
        this.owned = owned;
        this.nms = nms;
    }

    /** Whether NMS mode attached Mojang's loader. */
    public boolean attached() {
        return nms != null;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (name.equals(LayerLoader.class.getName())) {
            // The layer's jar has this class too: the layer must see this one (NmsMode attaches to it).
            return LayerLoader.class;
        }
        ClassLoader n = nms;
        if (n != null && owned.test(name)) {
            return n.loadClass(name);
        }
        try {
            return loadOwn(name, resolve);
        } catch (ClassNotFoundException e) {
            if (n == null) {
                throw e;
            }
            return n.loadClass(name);
        }
    }

    private Class<?> loadOwn(String name, boolean resolve) throws ClassNotFoundException {
        return super.loadClass(name, resolve);
    }

    /**
     * The CraftBukkit entity classes and the Mojang type of their {@code getHandle()}. Without NMS
     * mode they declare no member that names Mojang's types (plugins reflect over them, LuckPerms);
     * in NMS mode they declare {@code getHandle()} as on Paper, for plugins that look it up with
     * {@code getDeclaredMethod} (ViaVersion, LevelledMobs).
     */
    private static final java.util.Map<String, String> HANDLES = java.util.Map.of(
            "org.bukkit.craftbukkit.entity.CraftEntity", "net/minecraft/world/entity/Entity",
            "org.bukkit.craftbukkit.entity.CraftLivingEntity", "net/minecraft/world/entity/LivingEntity",
            "org.bukkit.craftbukkit.entity.CraftHumanEntity", "net/minecraft/world/entity/player/Player",
            "org.bukkit.craftbukkit.entity.CraftPlayer", "net/minecraft/server/level/ServerPlayer");

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if (nms == null || !HANDLES.containsKey(name)) {
            return super.findClass(name);
        }
        URL url = findResource(name.replace('.', '/') + ".class");
        if (url == null) {
            throw new ClassNotFoundException(name);
        }
        try (java.io.InputStream in = url.openStream()) {
            byte[] bytes = declareHandle(name, in.readAllBytes());
            return defineClass(name, bytes, 0, bytes.length);
        } catch (java.io.IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    /**
     * The class file of a CraftBukkit entity class ({@link #HANDLES}) with its own {@code getHandle()},
     * which calls its superclass's; other classes unchanged.
     */
    public static byte[] declareHandle(String name, byte[] bytes) {
        String handle = HANDLES.get(name);
        if (handle == null) {
            return bytes;
        }
        java.lang.classfile.ClassFile cf = java.lang.classfile.ClassFile.of();
        java.lang.classfile.ClassModel model = cf.parse(bytes);
        java.lang.constant.ClassDesc owner = model.superclass().orElseThrow().asSymbol();
        java.lang.constant.MethodTypeDesc type = java.lang.constant.MethodTypeDesc.of(
                java.lang.constant.ClassDesc.ofInternalName(handle));
        return cf.transformClass(model, java.lang.classfile.ClassTransform.endHandler(cb -> cb.withMethodBody(
                "getHandle", type, java.lang.classfile.ClassFile.ACC_PUBLIC,
                code -> code.aload(0).invokespecial(owner, "getHandle", type).areturn())));
    }

    private URL findResourceOwn(String name) {
        return super.getResource(name);
    }

    @Override
    public URL getResource(String name) {
        URL url = super.getResource(name);
        ClassLoader n = nms;
        return url != null || n == null ? url : n.getResource(name);
    }
}
