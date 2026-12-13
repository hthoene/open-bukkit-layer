// SPDX-License-Identifier: Apache-2.0
// Gives the compiled adapter classes (compat/*) methods that differ from another only in their
// return type, which Java source cannot declare but the JVM allows: a method named
// <name>$$<anything> is renamed to <name>. A plugin whose versions changed a method's return type
// (Multiverse-Core's SpawnCategoryMapper.getSpawnCategory) then finds the one its version calls.
// Fails when the renamed method's descriptor is taken already.
// Usage: java scripts/ReturnOverloads.java <classes dir>

import java.lang.classfile.ClassBuilder;
import java.lang.classfile.ClassElement;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public class ReturnOverloads {
    private static final String MARK = "$$";

    public static void main(String[] args) throws Exception {
        ClassFile cf = ClassFile.of();
        try (var files = Files.walk(Path.of(args[0]))) {
            for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                ClassModel model = cf.parse(Files.readAllBytes(p));
                if (model.methods().stream()
                        .allMatch(m -> target(m).equals(m.methodName().stringValue()))) {
                    continue;
                }
                Set<String> taken = new HashSet<>();
                for (MethodModel m : model.methods()) {
                    if (!taken.add(target(m) + m.methodType().stringValue())) {
                        throw new IllegalStateException(
                                p + ": " + target(m) + m.methodType().stringValue() + " is declared twice");
                    }
                }
                Files.write(p, cf.transformClass(model, ReturnOverloads::rename));
            }
        }
    }

    /** The method's name after the build (synthetic methods, such as lambda bodies, keep theirs). */
    private static String target(MethodModel m) {
        String name = m.methodName().stringValue();
        int at = name.indexOf(MARK);
        return at <= 0 || (m.flags().flagsMask() & ClassFile.ACC_SYNTHETIC) != 0 ? name : name.substring(0, at);
    }

    private static void rename(ClassBuilder b, ClassElement e) {
        if (e instanceof MethodModel m && !target(m).equals(m.methodName().stringValue())) {
            b.withMethod(target(m), m.methodTypeSymbol(), m.flags().flagsMask(), mb -> m.forEach(mb::with));
        } else {
            b.with(e);
        }
    }
}
