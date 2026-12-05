// SPDX-License-Identifier: Apache-2.0
// Measures how much of the Paper API the layer implements, from the class files alone (nothing is
// loaded or run). Counted are the abstract methods of the API interfaces that the server provides
// to plugins (every interface reachable from Server, Bukkit, the events and the other API classes
// through return and field types, and their subinterfaces; interfaces that plugins implement and
// interfaces that the API implements itself are left out). A method is
//   implemented: a layer class that serves the interface has it and the method can return;
//   throws:      every such method always throws (a stub naming the method);
//   missing:     no layer class has it (the layer's generated classes throw for it).
// A layer class (or a layer interface with default methods) serves an interface when it implements
// (extends) it, and a family base (an abstract class
// whose generated subclasses take the subinterfaces of its interface at run time, e.g. every
// entity interface for VEntity) serves the family's subinterfaces too.
// Usage: java scripts/ApiCoverage.java <paper-api.jar> <layer classes dir> <out dir>
//            [<family base>=<interface>]...
// Writes <out dir>/coverage.md (per package), <out dir>/methods.tsv (every method with status) and
// <out dir>/check.tsv (the methods that are not implemented and the types that inherit them, the
// data of Soulshale's `soulshale check`).

import java.io.IOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.ReturnInstruction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ApiCoverage {
    record Method(String name, String desc, int flags, boolean returns, String signature) {
        String key() {
            return name + desc.substring(0, desc.indexOf(')') + 1);
        }
    }

    record Type(String name, int flags, String superName, List<String> interfaces, List<Method> methods,
            Set<String> referenced, boolean api) {
        boolean isInterface() {
            return (flags & ClassFile.ACC_INTERFACE) != 0;
        }

        boolean isPublic() {
            return (flags & ClassFile.ACC_PUBLIC) != 0;
        }
    }

    /** API interfaces that plugins implement (callbacks, plugin classes), never the server. */
    static final List<String> PLUGIN_SIDE = List.of(
            "org/bukkit/command/CommandExecutor", "org/bukkit/command/TabCompleter", "org/bukkit/command/TabExecutor",
            "org/bukkit/event/Listener", "org/bukkit/plugin/EventExecutor", "org/bukkit/plugin/Plugin",
            "org/bukkit/plugin/PluginLoader", "org/bukkit/configuration/serialization/ConfigurationSerializable",
            "org/bukkit/conversations/", "org/bukkit/metadata/MetadataValue", "org/bukkit/plugin/messaging/PluginMessageListener",
            "org/bukkit/help/HelpTopicFactory", "org/bukkit/util/Consumer", "io/papermc/paper/plugin/bootstrap/",
            "io/papermc/paper/plugin/loader/", "io/papermc/paper/plugin/provider/", "io/papermc/paper/plugin/lifecycle/event/handler/",
            "io/papermc/paper/command/brigadier/BasicCommand", "io/papermc/paper/chat/ChatRenderer",
            "org/bukkit/persistence/PersistentDataType", "io/papermc/paper/plugin/entrypoint/",
            "io/papermc/paper/plugin/configuration/");

    static final Pattern CLASS_REF = Pattern.compile("L([\\w/$]+)[<;]");

    public static void main(String[] args) throws IOException {
        Map<String, Type> types = new HashMap<>();
        try (JarFile jar = new JarFile(args[0])) {
            for (var e : java.util.Collections.list(jar.entries())) {
                if (e.getName().endsWith(".class") && !e.getName().contains("module-info")) {
                    Type t = read(jar.getInputStream(e).readAllBytes(), true);
                    types.put(t.name, t);
                }
            }
        }
        Path layer = Path.of(args[1]);
        try (var files = Files.walk(layer)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                Type t = read(Files.readAllBytes(p), false);
                types.put(t.name, t);
            }
        }
        Map<String, String> families = new HashMap<>();
        for (int i = 3; i < args.length; i++) {
            String[] kv = args[i].split("=", 2);
            families.put(kv[0].replace('.', '/'), kv[1].replace('.', '/'));
        }

        Map<String, Set<String>> subinterfaces = new HashMap<>();
        for (Type t : types.values()) {
            if (t.api && t.isInterface()) {
                for (String s : t.interfaces) {
                    subinterfaces.computeIfAbsent(s, k -> new HashSet<>()).add(t.name);
                }
            }
        }
        // Interfaces with a concrete implementation inside the API itself (MemorySection, JavaPlugin...).
        Set<String> apiImplemented = new HashSet<>();
        for (Type t : types.values()) {
            if (t.api && !t.isInterface() && (t.flags & ClassFile.ACC_ABSTRACT) == 0) {
                apiImplemented.addAll(supertypes(types, t.name));
            }
        }

        // Server-provided interfaces: reachable through return/field types, closed under subinterfaces.
        Deque<String> work = new ArrayDeque<>();
        work.add("org/bukkit/Server");
        for (Type t : types.values()) {
            if (t.api && !t.isInterface() && t.isPublic()) {
                work.addAll(t.referenced);
            }
        }
        Set<String> reached = new LinkedHashSet<>();
        while (!work.isEmpty()) {
            String n = work.pop();
            Type t = types.get(n);
            if (t == null || !t.api || !t.isInterface() || !t.isPublic() || !reached.add(n)) {
                continue;
            }
            work.addAll(t.referenced);
            work.addAll(subinterfaces.getOrDefault(n, Set.of()));
        }

        // Layer types serving each interface (also the layer's interfaces whose default methods the
        // generated classes take, e.g. an inventory kind's named slots).
        Map<String, List<Type>> serving = new HashMap<>();
        for (Type t : types.values()) {
            if (t.api) {
                continue;
            }
            for (String s : supertypes(types, t.name)) {
                serving.computeIfAbsent(s, k -> new ArrayList<>()).add(t);
            }
        }

        record Row(String pkg, String type, String method, String status, String internal) {}
        List<Row> rows = new ArrayList<>();
        for (String i : reached) {
            if (PLUGIN_SIDE.stream().anyMatch(i::startsWith) || apiImplemented.contains(i)) {
                continue;
            }
            Type t = types.get(i);
            List<Type> candidates = new ArrayList<>(serving.getOrDefault(i, List.of()));
            Set<String> supers = supertypes(types, i);
            families.forEach((base, root) -> {
                if (supers.contains(root) && types.containsKey(base)) {
                    candidates.add(types.get(base));
                }
            });
            String pkg = i.substring(0, i.lastIndexOf('/')).replace('/', '.');
            for (Method m : t.methods) {
                if ((m.flags & ClassFile.ACC_ABSTRACT) == 0 || (m.flags & ClassFile.ACC_SYNTHETIC) != 0
                        || isObjectMethod(m)) {
                    continue;
                }
                String status = "missing";
                for (Type c : candidates) {
                    Method found = find(types, c.name, m.key());
                    if (found != null) {
                        if (found.returns) {
                            status = "implemented";
                            break;
                        }
                        status = "throws";
                    }
                }
                rows.add(new Row(pkg, i.substring(i.lastIndexOf('/') + 1).replace('$', '.'),
                        m.name + m.desc, status, i));
            }
        }

        Map<String, int[]> perPackage = new TreeMap<>();
        int[] total = new int[4];
        for (Row r : rows) {
            int[] c = perPackage.computeIfAbsent(r.pkg, k -> new int[4]);
            int idx = switch (r.status) {
                case "implemented" -> 0;
                case "throws" -> 1;
                default -> 2;
            };
            c[idx]++;
            c[3]++;
            total[idx]++;
            total[3]++;
        }
        StringBuilder md = new StringBuilder();
        md.append("| Package | Methods | Implemented | Throws | Missing | % |\n|---|---:|---:|---:|---:|---:|\n");
        perPackage.forEach((p, c) -> md.append(line(p, c)));
        md.append(line("**Total**", total));
        Path out = Path.of(args[2]);
        Files.createDirectories(out);
        Files.writeString(out.resolve("coverage.md"), md.toString());
        StringBuilder tsv = new StringBuilder("package\tinterface\tmethod\tstatus\n");
        rows.stream().sorted(java.util.Comparator.comparing(Row::pkg).thenComparing(Row::type).thenComparing(Row::method))
                .forEach(r -> tsv.append(r.pkg).append('\t').append(r.type).append('\t').append(r.method).append('\t')
                        .append(r.status).append('\n'));
        Files.writeString(out.resolve("methods.tsv"), tsv.toString());
        // For Soulshale's `soulshale check`: the methods that are not implemented (M <interface>
        // <method>) and every API type that inherits some of them (S <type> <those supertypes>).
        Map<String, List<String>> gaps = new TreeMap<>();
        for (Row r : rows) {
            if (!r.status.equals("implemented")) {
                gaps.computeIfAbsent(r.internal, k -> new ArrayList<>()).add(r.method);
            }
        }
        StringBuilder check = new StringBuilder();
        gaps.forEach((t, ms) -> ms.stream().sorted()
                .forEach(m -> check.append("M\t").append(t).append('\t').append(m).append('\n')));
        types.values().stream().filter(t -> t.api && t.isPublic()).map(Type::name).sorted().forEach(n -> {
            List<String> supers = supertypes(types, n).stream()
                    .filter(s -> !s.equals(n) && gaps.containsKey(s)).sorted().toList();
            if (!supers.isEmpty()) {
                check.append("S\t").append(n).append('\t').append(String.join(",", supers)).append('\n');
            }
        });
        Files.writeString(out.resolve("check.tsv"), check.toString());
        System.out.print(md);
        System.out.printf("%d interfaces, %d methods: %.1f %% implemented (written to %s)%n",
                rows.stream().map(r -> r.pkg + "." + r.type).distinct().count(), total[3], 100.0 * total[0] / total[3], out);
    }

    static String line(String name, int[] c) {
        return String.format("| %s | %d | %d | %d | %d | %.1f |%n", name, c[3], c[0], c[1], c[2], 100.0 * c[0] / c[3]);
    }

    static boolean isObjectMethod(Method m) {
        return (m.name.equals("equals") && m.desc.equals("(Ljava/lang/Object;)Z"))
                || (m.name.equals("hashCode") && m.desc.equals("()I"))
                || (m.name.equals("toString") && m.desc.equals("()Ljava/lang/String;"));
    }

    /** All supertypes (classes and interfaces, the type itself included) that are known. */
    static Set<String> supertypes(Map<String, Type> types, String name) {
        Set<String> out = new HashSet<>();
        Deque<String> work = new ArrayDeque<>(List.of(name));
        while (!work.isEmpty()) {
            String n = work.pop();
            Type t = types.get(n);
            if (t == null || !out.add(n)) {
                continue;
            }
            if (t.superName != null) {
                work.add(t.superName);
            }
            work.addAll(t.interfaces);
        }
        return out;
    }

    /** The concrete method with the key in the class or its superclasses (layer or API), or a default method. */
    static Method find(Map<String, Type> types, String cls, String key) {
        for (String n = cls; n != null; ) {
            Type t = types.get(n);
            if (t == null) {
                break;
            }
            for (Method m : t.methods) {
                if ((m.flags & ClassFile.ACC_ABSTRACT) == 0 && m.key().equals(key)) {
                    return m;
                }
            }
            n = t.superName;
        }
        for (String s : supertypes(types, cls)) {
            Type t = types.get(s);
            if (t.isInterface()) {
                for (Method m : t.methods) {
                    if ((m.flags & (ClassFile.ACC_ABSTRACT | ClassFile.ACC_STATIC)) == 0 && m.key().equals(key)) {
                        return m;
                    }
                }
            }
        }
        return null;
    }

    static Type read(byte[] bytes, boolean api) {
        ClassModel c = ClassFile.of().parse(bytes);
        List<Method> methods = new ArrayList<>();
        Set<String> referenced = new HashSet<>();
        boolean isPublicType = (c.flags().flagsMask() & ClassFile.ACC_PUBLIC) != 0;
        for (MethodModel m : c.methods()) {
            int flags = m.flags().flagsMask();
            boolean returns = m.findAttribute(Attributes.code())
                    .map(code -> ((CodeModel) code).elementStream().anyMatch(e -> e instanceof ReturnInstruction))
                    .orElse(false);
            String sig = m.findAttribute(Attributes.signature()).map(s -> s.signature().stringValue()).orElse(null);
            methods.add(new Method(m.methodName().stringValue(), m.methodType().stringValue(), flags, returns, sig));
            if (api && isPublicType && (flags & (ClassFile.ACC_PUBLIC | ClassFile.ACC_PROTECTED)) != 0) {
                String desc = m.methodType().stringValue();
                refs(desc.substring(desc.indexOf(')') + 1), referenced);
                if (sig != null) {
                    refs(sig.substring(sig.lastIndexOf(')') + 1), referenced);
                }
            }
        }
        if (api && isPublicType) {
            for (var f : c.fields()) {
                if ((f.flags().flagsMask() & ClassFile.ACC_PUBLIC) != 0) {
                    refs(f.fieldType().stringValue(), referenced);
                    f.findAttribute(Attributes.signature()).ifPresent(s -> refs(s.signature().stringValue(), referenced));
                }
            }
        }
        return new Type(c.thisClass().asInternalName(), c.flags().flagsMask(),
                c.superclass().map(s -> s.asInternalName()).orElse(null),
                c.interfaces().stream().map(i -> i.asInternalName()).toList(), methods, referenced, api);
    }

    static void refs(String descriptor, Set<String> out) {
        Matcher m = CLASS_REF.matcher(descriptor);
        while (m.find()) {
            out.add(m.group(1));
        }
    }
}
