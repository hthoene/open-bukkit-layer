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
