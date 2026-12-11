// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms.boot;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs {@code org.openbukkit.nms.SelfTest} inside a {@link MojangLoader}, as NMS mode does:
 * {@code java -cp <libraries> org.openbukkit.nms.boot.TestLaunch <nms classes:test classes:Mojang jars>}.
 */
public final class TestLaunch {
    private TestLaunch() {}

    public static void main(String[] args) throws Exception {
        List<URL> urls = new ArrayList<>();
        for (String p : args[0].split(File.pathSeparator)) {
            urls.add(new File(p).toURI().toURL());
        }
        MojangLoader loader = new MojangLoader(urls.toArray(URL[]::new), TestLaunch.class.getClassLoader());
        Thread.currentThread().setContextClassLoader(loader);
        Class.forName("org.openbukkit.nms.SelfTest", true, loader)
                .getMethod("main", String[].class)
                .invoke(null, (Object) java.util.Arrays.copyOfRange(args, 1, args.length));
    }
}
