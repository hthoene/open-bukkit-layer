// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms.boot;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.function.Consumer;

/** A class loader that can tell which classes it defines (the layer notes those of the first joins). */
public abstract class ToldLoader extends URLClassLoader {
    static {
        ClassLoader.registerAsParallelCapable();
    }

    private volatile Consumer<String> defined;

    ToldLoader(String name, URL[] urls, ClassLoader parent) {
        super(name, urls, parent);
    }

    /** Tells {@code defined} the name of each class this loader defines from now on; null: no more. */
    public void onDefined(Consumer<String> defined) {
        this.defined = defined;
    }

    @Override
    protected final Class<?> findClass(String name) throws ClassNotFoundException {
        Class<?> c = define(name);
        Consumer<String> told = defined;
        if (told != null) {
            told.accept(name);
        }
        return c;
    }

    /** What {@link #findClass} does: defines the class from the jars. */
    protected Class<?> define(String name) throws ClassNotFoundException {
        return super.findClass(name);
    }
}
