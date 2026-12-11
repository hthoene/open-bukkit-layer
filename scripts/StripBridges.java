// SPDX-License-Identifier: Apache-2.0
// Removes the bridge methods javac adds for covariant getHandle() overrides from the compiled
// CraftBukkit compatibility classes (org/bukkit/craftbukkit/**): a bridge returns a subclass of
// one of Mojang's classes as its superclass, so the JVM verifier would load Mojang's classes
// whenever such a class is loaded, also without NMS mode. Without the bridge, every descriptor
// still has exactly one implementation (the topmost class's, which returns the right mirror).
// Usage: java scripts/StripBridges.java <classes dir>

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.MethodModel;
import java.nio.file.Files;
import java.nio.file.Path;

public class StripBridges {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0], "org", "bukkit", "craftbukkit");
        if (!Files.isDirectory(root)) {
            return;
        }
        ClassFile cf = ClassFile.of();
        try (var files = Files.walk(root)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                var model = cf.parse(Files.readAllBytes(p));
                boolean any = model.methods().stream().anyMatch(StripBridges::bridge);
                if (any) {
                    Files.write(
                            p,
                            cf.transformClass(
                                    model, ClassTransform.dropping(e -> e instanceof MethodModel m && bridge(m))));
                }
            }
        }
    }

    private static boolean bridge(MethodModel m) {
        return m.methodName().stringValue().equals("getHandle") && (m.flags().flagsMask() & ClassFile.ACC_BRIDGE) != 0;
    }
}
