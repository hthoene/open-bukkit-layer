// SPDX-License-Identifier: Apache-2.0
// Measures how much of the Paper API the layer implements, from the class files alone (nothing is
// loaded or run). Counted are the abstract methods of the API interfaces that the server provides
// to plugins (every interface reachable from Server, Bukkit, the events and the other API classes
// through return and field types, and their subinterfaces; interfaces that plugins implement and
// interfaces that the API implements itself are left out). A method is
//   implemented: a layer class that serves the interface has it and the method can return;
//   throws:      every such method always throws (a stub naming the method);
//   missing:     no layer class has it (the layer's generated classes throw for it);
//   mismatch:    a layer class has the name and parameters but another return type (counted as
//                missing: the JVM links calls by the full descriptor, so they never reach it).
// Two more kinds of rows count what the interface scan alone does not see:
//   classes:  the abstract methods (and the methods whose API body only throws) of the API classes
//             the server subclasses: registry entry types (Enchantment, PotionEffectType, GameRule...,
//             found through the type arguments of RegistryKey) and the Spigot inner classes;
//   delegates: the API's own concrete methods that end up calling a counted method (directly or
//             through other API methods, e.g. Material.isInteractable -> BlockType.isInteractable).
//             They are implemented when every counted method they reach is, else "indirect" (the
//             first unimplemented method they reach is in the via column).
// A layer class (or a layer interface with default methods) serves an interface when it implements
// (extends) it, and a family base (an abstract class
// whose generated subclasses take the subinterfaces of its interface at run time, e.g. every
// entity interface for VEntity) serves the family's subinterfaces too.
// Usage: java scripts/ApiCoverage.java <paper-api.jar> <layer classes dir> <out dir>
//            [<family base>=<interface>]... [--check]
// --check: fails when a method is a mismatch (the quick check).
// Writes <out dir>/coverage.md (per package) and <out dir>/methods.tsv (every method with status).

import java.io.IOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.InvokeInstruction;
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
    record Method(String name, String desc, int flags, boolean returns, String signature, List<String> calls) {
        String key() {
            return name + desc.substring(0, desc.indexOf(')') + 1);
        }
    }

    record Type(
            String name,
            int flags,
            String superName,
            List<String> interfaces,
            List<Method> methods,
            Set<String> referenced,
            boolean api) {
        boolean isInterface() {
            return (flags & ClassFile.ACC_INTERFACE) != 0;
        }

        boolean isPublic() {
            return (flags & ClassFile.ACC_PUBLIC) != 0;
        }
    }

    /** API interfaces that plugins implement (callbacks, plugin classes), never the server. */
    static final List<String> PLUGIN_SIDE = List.of(
            "org/bukkit/command/CommandExecutor",
            "org/bukkit/command/TabCompleter",
            "org/bukkit/command/TabExecutor",
            "org/bukkit/event/Listener",
            "org/bukkit/plugin/EventExecutor",
            "org/bukkit/plugin/Plugin",
            "org/bukkit/plugin/PluginLoader",
            "org/bukkit/configuration/serialization/ConfigurationSerializable",
            "org/bukkit/conversations/",
            "org/bukkit/metadata/MetadataValue",
            "org/bukkit/plugin/messaging/PluginMessageListener",
            "org/bukkit/help/HelpTopicFactory",
            "org/bukkit/util/Consumer",
            "io/papermc/paper/plugin/bootstrap/",
            "io/papermc/paper/plugin/loader/",
            "io/papermc/paper/plugin/provider/",
            "io/papermc/paper/plugin/lifecycle/event/handler/",
            "io/papermc/paper/command/brigadier/BasicCommand",
            "io/papermc/paper/chat/ChatRenderer",
            "org/bukkit/persistence/PersistentDataType",
            "io/papermc/paper/plugin/entrypoint/",
            "io/papermc/paper/plugin/configuration/",
            "org/bukkit/permissions/PermissionRemovedExecutor",
            "org/bukkit/util/BlockTransformer",
            "org/bukkit/util/EntityTransformer");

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
        boolean check = false;
        for (int i = 3; i < args.length; i++) {
            if (args[i].equals("--check")) {
                check = true;
                continue;
            }
            String[] kv = args[i].split("=", 2);
            families.put(kv[0].replace('.', '/'), kv[1].replace('.', '/'));
        }

        // Interfaces with a concrete implementation inside the API itself (MemorySection, JavaPlugin...).
        Set<String> apiImplemented = new HashSet<>();
        for (Type t : types.values()) {
            if (t.api && !t.isInterface() && (t.flags & ClassFile.ACC_ABSTRACT) == 0) {
                apiImplemented.addAll(supertypes(types, t.name));
            }
        }

        Set<String> reached = reachedInterfaces(types);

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

        List<Row> rows = new ArrayList<>();
        Map<String, String> rowStatus = new HashMap<>();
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
                if ((m.flags & ClassFile.ACC_ABSTRACT) == 0
                        || (m.flags & ClassFile.ACC_SYNTHETIC) != 0
                        || isObjectMethod(m)) {
                    continue;
                }
                String[] result =
                        status(types, candidates.stream().map(Type::name).toList(), m);
                String status = result[0];
                rows.add(new Row("interfaces", pkg, simple(i), m.name + m.desc, status, result[1]));
                rowStatus.put(i + "." + m.key(), status);
            }
        }
        classRows(types, rows, rowStatus);
        delegateRows(types, reached, serving, rows, rowStatus);

        Map<String, int[]> perPackage = new TreeMap<>();
        Map<String, int[]> perKind = new java.util.LinkedHashMap<>();
        int[] total = new int[5];
        for (Row r : rows) {
            int idx = switch (r.status) {
                case "implemented" -> 0;
                case "throws" -> 1;
                case "indirect" -> 3;
                default -> 2;
            };
            for (int[] c : List.of(
                    perPackage.computeIfAbsent(r.pkg, k -> new int[5]),
                    perKind.computeIfAbsent(r.kind, k -> new int[5]),
                    total)) {
                c[idx]++;
                c[4]++;
            }
        }
        StringBuilder md = new StringBuilder();
        String head =
                " | Methods | Implemented | Throws | Missing | Indirect | % |\n|---|---:|---:|---:|---:|---:|---:|\n";
        md.append("| Package").append(head);
        perPackage.forEach((p, c) -> md.append(line(p, c)));
        md.append(line("**Total**", total));
        md.append("\n| Kind").append(head);
        perKind.forEach((k, c) -> md.append(line(k, c)));
        Path out = Path.of(args[2]);
        Files.createDirectories(out);
        Files.writeString(out.resolve("coverage.md"), md.toString());
        writeTsv(rows, out);
        if (!check) {
            System.out.print(md);
        }
        System.out.printf(
                "%d types, %d methods: %.1f %% implemented (written to %s)%n",
                rows.stream().map(r -> r.pkg + "." + r.type).distinct().count(),
                total[4],
                100.0 * total[0] / total[4],
                out);
        List<Row> mismatches =
                rows.stream().filter(r -> r.status.equals("mismatch")).toList();
        for (Row r : mismatches) {
            System.out.println("error: " + r.pkg + "." + r.type + "." + r.method + " is served by " + r.via
                    + " (another return type): implement it with the API's descriptor");
        }
        if (check && !mismatches.isEmpty()) {
            System.exit(1);
        }
    }

    /** Server-provided interfaces: reachable through return/field types, closed under subinterfaces. */
    static Set<String> reachedInterfaces(Map<String, Type> types) {
        Map<String, Set<String>> subinterfaces = new HashMap<>();
        for (Type t : types.values()) {
            if (t.api && t.isInterface()) {
                for (String s : t.interfaces) {
                    subinterfaces.computeIfAbsent(s, k -> new HashSet<>()).add(t.name);
                }
            }
        }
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
        return reached;
    }

    /** Writes every row to {@code methods.tsv} in {@code out}, sorted by package, type and method. */
    static void writeTsv(List<Row> rows, Path out) throws IOException {
        StringBuilder tsv = new StringBuilder("package\ttype\tmethod\tstatus\tkind\tvia\n");
        rows.stream()
                .sorted(java.util.Comparator.comparing(Row::pkg)
                        .thenComparing(Row::type)
                        .thenComparing(Row::method))
                .forEach(r -> tsv.append(r.pkg)
                        .append('\t')
                        .append(r.type)
                        .append('\t')
                        .append(r.method)
                        .append('\t')
                        .append(r.status)
                        .append('\t')
                        .append(r.kind)
                        .append('\t')
                        .append(r.via)
                        .append('\n'));
        Files.writeString(out.resolve("methods.tsv"), tsv.toString());
    }

    record Row(String kind, String pkg, String type, String method, String status, String via) {}

    static String line(String name, int[] c) {
        return String.format(
                "| %s | %d | %d | %d | %d | %d | %.1f |%n", name, c[4], c[0], c[1], c[2], c[3], 100.0 * c[0] / c[4]);
    }

    static String pkg(String type) {
        return type.substring(0, type.lastIndexOf('/')).replace('/', '.');
    }

    static String simple(String type) {
        return type.substring(type.lastIndexOf('/') + 1).replace('$', '.');
    }

    /**
     * The API classes the server subclasses: registry entry types that are classes (the type
     * arguments of RegistryKey's constants) and the Spigot inner classes. Counted are their abstract
     * methods and the methods whose API body only throws, as served by the layer's subclasses.
     */
    static void classRows(Map<String, Type> types, List<Row> rows, Map<String, String> rowStatus) {
        Set<String> classes = new java.util.TreeSet<>();
        for (Type t : types.values()) {
            if (t.api && !t.isInterface() && t.isPublic() && t.name.endsWith("$Spigot")) {
                classes.add(t.name);
            }
        }
        Type registryKey = types.get("io/papermc/paper/registry/RegistryKey");
        if (registryKey != null) {
            for (String r : registryKey.referenced) {
                Type t = types.get(r);
                if (t != null && t.api && !t.isInterface() && (t.flags & ClassFile.ACC_ABSTRACT) != 0) {
                    classes.add(r);
                }
            }
        }
        for (String c : classes) {
            Type t = types.get(c);
            List<String> candidates = new ArrayList<>();
            for (Type l : types.values()) {
                if (!l.api && !l.isInterface() && supertypes(types, l.name).contains(c)) {
                    candidates.add(l.name);
                }
            }
            candidates.add(c);
            for (Method m : t.methods) {
                boolean abs = (m.flags & ClassFile.ACC_ABSTRACT) != 0;
                if ((m.flags & ClassFile.ACC_PUBLIC) == 0
                        || (m.flags & (ClassFile.ACC_STATIC | ClassFile.ACC_SYNTHETIC)) != 0
                        || m.name.startsWith("<")
                        || isObjectMethod(m)
                        || (!abs && m.returns)) {
                    continue;
                }
                String[] result = status(types, candidates, m);
                String status = result[0];
                rows.add(new Row("classes", pkg(c), simple(c), m.name + m.desc, status, result[1]));
                rowStatus.put(c + "." + m.key(), status);
            }
        }
    }

    /**
     * The API's own concrete methods that reach counted methods: implemented when all reached
     * counted methods are, "indirect" otherwise. Default methods the layer overrides are left out.
     */
    static void delegateRows(
            Map<String, Type> types,
            Set<String> reached,
            Map<String, List<Type>> serving,
            List<Row> rows,
            Map<String, String> rowStatus) {
        // Node state: 0 = reaches nothing counted, 1 = reaches only implemented ones, 2 = reaches a gap.
        Map<String, Integer> state = new HashMap<>();
        Map<String, String> via = new HashMap<>();
        Map<String, Method> nodes = new HashMap<>();
        for (Type t : types.values()) {
            if (t.api) {
                for (Method m : t.methods) {
                    if ((m.flags & ClassFile.ACC_ABSTRACT) == 0 && !m.calls.isEmpty()) {
                        nodes.put(t.name + "." + m.name + m.desc, m);
                    }
                }
            }
        }
        Map<String, String> resolved = new HashMap<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var n : nodes.entrySet()) {
                int s = state.getOrDefault(n.getKey(), 0);
                if (s == 2) {
                    continue;
                }
                for (String call : n.getValue().calls) {
                    String r = resolved.computeIfAbsent(call, k -> resolve(types, k, rowStatus, nodes));
                    int callState;
                    String callVia;
                    if (r.startsWith("row:")) {
                        callVia = r.substring(4);
                        callState = rowStatus.get(callVia).equals("implemented") ? 1 : 2;
                    } else if (r.startsWith("api:")) {
                        callState = state.getOrDefault(r.substring(4), 0);
                        callVia = via.get(r.substring(4));
                    } else {
                        continue;
                    }
                    if (callState > s) {
                        s = callState;
                        state.put(n.getKey(), s);
                        if (s == 2) {
                            via.put(n.getKey(), callVia);
                        }
                        changed = true;
                    }
                    if (s == 2) {
                        break;
                    }
                }
            }
        }
        for (Type t : types.values()) {
            if (!t.api
                    || !t.isPublic()
                    || PLUGIN_SIDE.stream().anyMatch(t.name::startsWith)
                    || (t.isInterface() && !reached.contains(t.name))) {
                continue;
            }
            for (Method m : t.methods) {
                String k = t.name + "." + m.name + m.desc;
                int s = state.getOrDefault(k, 0);
                if (s == 0
                        || (m.flags & (ClassFile.ACC_PUBLIC | ClassFile.ACC_PROTECTED)) == 0
                        || (m.flags & ClassFile.ACC_SYNTHETIC) != 0
                        || m.name.equals("<clinit>")) {
                    continue;
                }
                if (t.isInterface()
                        && serving.getOrDefault(t.name, List.of()).stream()
                                .anyMatch(l -> l.methods.stream()
                                        .anyMatch(lm -> (lm.flags & ClassFile.ACC_ABSTRACT) == 0
                                                && lm.key().equals(m.key())))) {
                    continue;
                }
                String v = s == 2 ? via.getOrDefault(k, "") : "";
                rows.add(new Row(
                        "delegates",
                        pkg(t.name),
                        simple(t.name),
                        m.name + m.desc,
                        s == 2 ? "indirect" : "implemented",
                        v.replace('/', '.')));
            }
        }
    }

    /** What a call reaches: "row:" + a counted row's key, "api:" + an API method with code, or "". */
    static String resolve(
            Map<String, Type> types, String call, Map<String, String> rowStatus, Map<String, Method> nodes) {
        int dot = call.indexOf('.');
        String owner = call.substring(0, dot);
        String nameDesc = call.substring(dot + 1);
        String key = nameDesc.substring(0, nameDesc.indexOf(')') + 1);
        Deque<String> work = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!work.isEmpty()) {
            String n = work.pop();
            if (!seen.add(n)) {
                continue;
            }
            if (rowStatus.containsKey(n + "." + key)) {
                return "row:" + n + "." + key;
            }
            if (nodes.containsKey(n + "." + nameDesc)) {
                return "api:" + n + "." + nameDesc;
            }
            Type t = types.get(n);
            if (t != null) {
                if (t.superName != null) {
                    work.add(t.superName);
                }
                work.addAll(t.interfaces);
            }
        }
        return "";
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

    /**
     * {status, via} of an API method served by the candidates, matched by the full descriptor (the
     * JVM links by it): a candidate whose method has the name and parameters but another return
     * type does not serve it ("mismatch", via names that method), as calls compiled against the
     * API never reach it.
     */
    static String[] status(Map<String, Type> types, List<String> candidates, Method m) {
        String status = "missing";
        String via = "";
        // A covariant clone() is generated from the base's concrete clone() (Impl.of).
        boolean cloneMethod = m.name.equals("clone") && m.desc.startsWith("()");
        for (String c : candidates) {
            Method found = find(types, c, m.name + m.desc, true);
            if (found == null && cloneMethod) {
                found = find(types, c, m.key(), false);
            }
            if (found != null) {
                if (found.returns) {
                    return new String[] {"implemented", ""};
                }
                status = "throws";
            } else if (status.equals("missing") && (found = find(types, c, m.key(), false)) != null) {
                via = c.replace('/', '.') + "." + found.name + found.desc;
                status = "mismatch";
            }
        }
        return new String[] {status, status.equals("mismatch") ? via : ""};
    }

    /** The concrete method with the key in the class or its superclasses (layer or API), or a default method. */
    static Method find(Map<String, Type> types, String cls, String key) {
        return find(types, cls, key, false);
    }

    /** As {@link #find(Map, String, String)}, by name and full descriptor when {@code exact}. */
    static Method find(Map<String, Type> types, String cls, String key, boolean exact) {
        for (String n = cls; n != null; ) {
            Type t = types.get(n);
            if (t == null) {
                break;
            }
            for (Method m : t.methods) {
                if ((m.flags & (ClassFile.ACC_ABSTRACT | ClassFile.ACC_STATIC)) == 0
                        && (exact ? m.name + m.desc : m.key()).equals(key)) {
                    return m;
                }
            }
            n = t.superName;
        }
        for (String s : supertypes(types, cls)) {
            Type t = types.get(s);
            if (t.isInterface()) {
                for (Method m : t.methods) {
                    if ((m.flags & (ClassFile.ACC_ABSTRACT | ClassFile.ACC_STATIC)) == 0
                            && (exact ? m.name + m.desc : m.key()).equals(key)) {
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
            String sig = m.findAttribute(Attributes.signature())
                    .map(s -> s.signature().stringValue())
                    .orElse(null);
            List<String> calls = new ArrayList<>();
            if (api) {
                m.findAttribute(Attributes.code())
                        .ifPresent(code -> ((CodeModel) code).elementStream().forEach(e -> {
                            if (e instanceof InvokeInstruction ii) {
                                calls.add(ii.owner().asInternalName() + "."
                                        + ii.name().stringValue() + ii.type().stringValue());
                            }
                        }));
            }
            methods.add(
                    new Method(m.methodName().stringValue(), m.methodType().stringValue(), flags, returns, sig, calls));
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
                    f.findAttribute(Attributes.signature())
                            .ifPresent(s -> refs(s.signature().stringValue(), referenced));
                }
            }
        }
        return new Type(
                c.thisClass().asInternalName(),
                c.flags().flagsMask(),
                c.superclass().map(s -> s.asInternalName()).orElse(null),
                c.interfaces().stream().map(i -> i.asInternalName()).toList(),
                methods,
                referenced,
                api);
    }

    static void refs(String descriptor, Set<String> out) {
        Matcher m = CLASS_REF.matcher(descriptor);
        while (m.find()) {
            out.add(m.group(1));
        }
    }
}
