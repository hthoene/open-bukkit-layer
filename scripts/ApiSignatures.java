// SPDX-License-Identifier: Apache-2.0
// Signature check: the JVM links every call and field access by its full descriptor (name,
// parameter types, return or field type, static or not), so a member whose descriptor changed is
// gone for code compiled against the old one (NoSuchMethodError), even when one of the same name
// is there. From the class files alone (nothing is loaded or run), it checks
//   1. the older API that plugins may be built against (scripts/legacy-api.txt) against the
//      current one: every public or protected member of the older API that the current API no
//      longer has with the same descriptor (also through its supertypes) must either have an
//      adapter in the layer (LegacyAdapters, @Replaces) whose descriptor fits, or be listed in the
//      baseline (members Paper removed without a counterpart; the baseline only shrinks);
//   2. the layer's own classes that stand in for API classes of the same name: they must have
//      every public or protected member of the API class with the same descriptor.
// The layer's implementations of the API interfaces are compared by descriptor in
// scripts/ApiCoverage.java (--check).
// Usage: java scripts/ApiSignatures.java <older API jars> <current API jars> <layer classes dir>
//            <baseline> [--write]
// (jar lists separated by ':'); --write writes the baseline from the current differences.

import java.io.IOException;
import java.lang.classfile.AnnotationValue;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarFile;

public class ApiSignatures {
    record Member(String name, String desc, int flags) {}

    record Type(
            String name,
            int flags,
            String superName,
            List<String> interfaces,
            List<Member> methods,
            List<Member> fields) {}

    static final String ADAPTERS = "org/openbukkit/LegacyAdapters";
    static final String REPLACES = "Lorg/openbukkit/LegacyAdapters$Replaces;";

    public static void main(String[] args) throws IOException {
        Map<String, Type> older = new HashMap<>();
        Map<String, Type> current = new HashMap<>();
        for (String jar : args[0].split(":")) {
            readJar(jar, older);
        }
        for (String jar : args[1].split(":")) {
            readJar(jar, current);
        }
        Map<String, Type> layer = new HashMap<>();
        Map<String, MethodModel> adapterMethods = new HashMap<>();
        Path classes = Path.of(args[2]);
        try (var files = Files.walk(classes)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                ClassModel c = ClassFile.of().parse(Files.readAllBytes(p));
                Type t = type(c);
                layer.put(t.name, t);
                if (t.name.equals(ADAPTERS)) {
                    for (MethodModel m : c.methods()) {
                        replaced(m).ifPresent(r -> adapterMethods.put(r, m));
                    }
                }
            }
        }
        Path baselineFile = Path.of(args[3]);
        boolean write = args.length > 4 && args[4].equals("--write");
        List<String> errors = new ArrayList<>();

        // 1. Older API -> current API, with the layer's adapters.
        Map<String, String> differences = differences(older, current);
        Set<String> open = new TreeSet<>();
        for (var d : differences.entrySet()) {
            MethodModel adapter = adapterMethods.get(d.getKey());
            if (adapter == null) {
                open.add(d.getValue() + " " + d.getKey());
                continue;
            }
            String expected = expectedAdapter(d.getKey(), older);
            String actual = adapter.methodType().stringValue();
            if ((adapter.flags().flagsMask() & ClassFile.ACC_STATIC) == 0 || !actual.equals(expected)) {
                errors.add("LegacyAdapters." + adapter.methodName().stringValue() + actual + " replaces " + d.getKey()
                        + ": it must be static with the descriptor " + expected);
            }
        }
        for (String r : adapterMethods.keySet()) {
            if (!differences.containsKey(r)) {
                errors.add("LegacyAdapters replaces " + r
                        + ", which the current API has (or the older one never had): remove the adapter");
            }
        }
        if (write) {
            Files.writeString(baselineFile, String.join("\n", open) + (open.isEmpty() ? "" : "\n"));
            System.out.println("wrote " + open.size() + " differences to " + baselineFile);
        } else {
            Set<String> baseline = new TreeSet<>();
            for (String line : Files.readAllLines(baselineFile)) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    baseline.add(line.strip());
                }
            }
            for (String o : open) {
                if (!baseline.contains(o)) {
                    errors.add("older API member gone from the current API: " + o
                            + " (add an adapter to LegacyAdapters; only when Paper removed it without a counterpart,"
                            + " add the line to "
                            + baselineFile + ")");
                }
            }
            for (String b : baseline) {
                if (!open.contains(b)) {
                    errors.add(baselineFile + " lists " + b + ", which is no longer a difference: remove the line");
                }
            }
        }

        // 2. Layer classes standing in for API classes.
        for (Type l : layer.values()) {
            Type api = current.get(l.name);
            if (api == null) {
                continue;
            }
            for (Member m : api.methods) {
                if (visible(m.flags) && !m.name.equals("<clinit>") && find(layer, l.name, m, false) == null) {
                    errors.add(
                            "layer class " + l.name + " lacks " + m.name + m.desc + " of the API class of that name");
                }
            }
            for (Member f : api.fields) {
                if (visible(f.flags) && find(layer, l.name, f, true) == null) {
                    errors.add("layer class " + l.name + " lacks the field " + f.name + ":" + f.desc
                            + " of the API class of that name");
                }
            }
        }

        int adapted = differences.size() - open.size();
        System.out.printf(
                "signatures: %d older API members differ in the current API, %d adapted, %d removed (baseline)%n",
                differences.size(), adapted, open.size());
        if (!errors.isEmpty()) {
            errors.forEach(e -> System.out.println("error: " + e));
            System.exit(1);
        }
    }

    /**
     * The public and protected members of the older API's public types that the current API does not
     * have with the same descriptor, by key (owner.name(desc) or owner.name:type) -> kind (class,
     * kind, static, method, field).
     */
    static Map<String, String> differences(Map<String, Type> older, Map<String, Type> current) {
        Map<String, String> out = new TreeMap<>();
        for (Type t : older.values()) {
            if ((t.flags & ClassFile.ACC_PUBLIC) == 0) {
                continue;
            }
            Type now = current.get(t.name);
            if (now == null) {
                out.put(t.name, "class");
                continue;
            }
            if (((t.flags ^ now.flags) & ClassFile.ACC_INTERFACE) != 0) {
                out.put(t.name, "kind");
            }
            for (Member m : t.methods) {
                if (!visible(m.flags) || m.name.equals("<clinit>")) {
                    continue;
                }
                Member found = find(current, t.name, m, false);
                String key = t.name + "." + m.name + m.desc;
                if (found == null) {
                    out.put(key, "method");
                } else if (((found.flags ^ m.flags) & ClassFile.ACC_STATIC) != 0) {
                    out.put(key, "static");
                }
            }
            for (Member f : t.fields) {
                if (!visible(f.flags)) {
                    continue;
                }
                Member found = find(current, t.name, f, true);
                String key = t.name + "." + f.name + ":" + f.desc;
                if (found == null) {
                    out.put(key, "field");
                } else if (((found.flags ^ f.flags) & ClassFile.ACC_STATIC) != 0) {
                    out.put(key, "static");
                }
            }
        }
        return out;
    }

    /** The adapter descriptor for a replaced member: an instance method's takes the receiver first. */
    static String expectedAdapter(String key, Map<String, Type> older) {
        int dot = key.indexOf('.');
        String owner = key.substring(0, dot);
        String member = key.substring(dot + 1);
        int colon = member.indexOf(':');
        if (colon >= 0) {
            return "()" + member.substring(colon + 1);
        }
        String name = member.substring(0, member.indexOf('('));
        String desc = member.substring(member.indexOf('('));
        Member m = find(older, owner, new Member(name, desc, 0), false);
        if (m != null && (m.flags & ClassFile.ACC_STATIC) != 0) {
            return desc;
        }
        return "(L" + owner + ";" + desc.substring(1);
    }

    static boolean visible(int flags) {
        return (flags & (ClassFile.ACC_PUBLIC | ClassFile.ACC_PROTECTED)) != 0
                && (flags & ClassFile.ACC_SYNTHETIC) == 0;
    }

    /** The member with the name and descriptor in the type or its supertypes (the JDK's through reflection). */
    static Member find(Map<String, Type> types, String owner, Member m, boolean field) {
        Deque<String> work = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!work.isEmpty()) {
            String n = work.pop();
            if (!seen.add(n)) {
                continue;
            }
            Type t = types.get(n);
            if (t == null) {
                Member jdk = jdk(n, m, field);
                if (jdk != null) {
                    return jdk;
                }
                continue;
            }
            for (Member x : field ? t.fields : t.methods) {
                if (x.name.equals(m.name) && x.desc.equals(m.desc)) {
                    return x;
                }
            }
            if (t.superName != null) {
                work.add(t.superName);
            }
            work.addAll(t.interfaces);
        }
        return null;
    }

    static Member jdk(String owner, Member m, boolean field) {
        if (!owner.startsWith("java/")) {
            return null;
        }
        try {
            Class<?> c = Class.forName(owner.replace('/', '.'), false, null);
            if (field) {
                for (var f : c.getFields()) {
                    if (f.getName().equals(m.name)
                            && f.getType().descriptorString().equals(m.desc)) {
                        return new Member(m.name, m.desc, f.getModifiers());
                    }
                }
            } else {
                for (var x : c.getMethods()) {
                    if (x.getName().equals(m.name)
                            && java.lang.invoke.MethodType.methodType(x.getReturnType(), x.getParameterTypes())
                                    .descriptorString()
                                    .equals(m.desc)) {
                        return new Member(m.name, m.desc, x.getModifiers());
                    }
                }
            }
        } catch (ClassNotFoundException | LinkageError e) {
            // not a JDK type
        }
        return null;
    }

    static java.util.Optional<String> replaced(MethodModel m) {
        return m.findAttribute(Attributes.runtimeVisibleAnnotations())
                .flatMap(a -> a.annotations().stream()
                        .filter(x -> x.className().stringValue().equals(REPLACES))
                        .flatMap(x -> x.elements().stream())
                        .filter(e ->
                                e.name().stringValue().equals("value") && e.value() instanceof AnnotationValue.OfString)
                        .map(e -> ((AnnotationValue.OfString) e.value()).stringValue())
                        .findFirst());
    }

    static void readJar(String jar, Map<String, Type> out) throws IOException {
        try (JarFile j = new JarFile(jar)) {
            for (var e : java.util.Collections.list(j.entries())) {
                String n = e.getName();
                if (n.endsWith(".class") && !n.contains("module-info") && !n.startsWith("META-INF/")) {
                    Type t = type(ClassFile.of().parse(j.getInputStream(e).readAllBytes()));
                    out.putIfAbsent(t.name, t);
                }
            }
        }
    }

    static Type type(ClassModel c) {
        List<Member> methods = new ArrayList<>();
        List<Member> fields = new ArrayList<>();
        for (var m : c.methods()) {
            methods.add(new Member(
                    m.methodName().stringValue(),
                    m.methodType().stringValue(),
                    m.flags().flagsMask()));
        }
        for (var f : c.fields()) {
            fields.add(new Member(
                    f.fieldName().stringValue(),
                    f.fieldType().stringValue(),
                    f.flags().flagsMask()));
        }
        return new Type(
                c.thisClass().asInternalName(),
                c.flags().flagsMask(),
                c.superclass().map(s -> s.asInternalName()).orElse(null),
                c.interfaces().stream().map(i -> i.asInternalName()).toList(),
                methods,
                fields);
    }
}
