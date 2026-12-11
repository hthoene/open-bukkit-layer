// SPDX-License-Identifier: Apache-2.0
// Size limits of the Java sources (quick check): a file has at most 1500 lines, a method or a
// constructor at most 150 lines without blank and comment-only lines.
// Generated files are included. Parses with the JDK's compiler, one file at a time.
// Usage: java scripts/SizeCheck.java <file>...

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

public final class SizeCheck {
    private static final int FILE_LINES = 1500;
    private static final int METHOD_LINES = 150;

    private SizeCheck() {}

    public static void main(String[] args) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        List<String> problems = new ArrayList<>();
        try (var files = compiler.getStandardFileManager(null, null, null)) {
            for (String name : args) {
                String text = Files.readString(Path.of(name));
                String[] lines = text.split("\n", -1);
                int fileLines = text.endsWith("\n") ? lines.length - 1 : lines.length;
                if (fileLines > FILE_LINES) {
                    problems.add(name + ": " + fileLines + " lines (at most " + FILE_LINES + ")");
                }
                boolean[] code = codeLines(text, lines.length);
                var task = (JavacTask) compiler.getTask(
                        null, files, d -> {}, List.of("-proc:none"), null, files.getJavaFileObjects(name));
                SourcePositions positions = Trees.instance(task).getSourcePositions();
                for (CompilationUnitTree unit : task.parse()) {
                    var map = unit.getLineMap();
                    new TreeScanner<Void, Void>() {
                        @Override
                        public Void visitMethod(MethodTree m, Void v) {
                            measure(m, m.getName().toString());
                            return super.visitMethod(m, v);
                        }

                        private void measure(Tree t, String what) {
                            long start = positions.getStartPosition(unit, t);
                            long end = positions.getEndPosition(unit, t);
                            if (start < 0 || end < 0) {
                                return;
                            }
                            int first = (int) map.getLineNumber(start);
                            int last = (int) map.getLineNumber(end);
                            int n = 0;
                            for (int line = first; line <= last; line++) {
                                if (code[line - 1]) {
                                    n++;
                                }
                            }
                            if (n > METHOD_LINES) {
                                problems.add(name + ":" + first + ": method " + what + " has " + n
                                        + " lines without blank and comment lines (at most " + METHOD_LINES + ")");
                            }
                        }
                    }.scan(unit, null);
                }
            }
        }
        for (String p : problems) {
            System.err.println(p);
        }
        if (!problems.isEmpty()) {
            System.exit(1);
        }
    }

    /** Per line (0-based): whether it holds anything besides white space and comments. */
    private static boolean[] codeLines(String s, int count) {
        boolean[] code = new boolean[count];
        int line = 0;
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\n') {
                line++;
                i++;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                while (i < n && s.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                i += 2;
                while (i < n && !(s.charAt(i) == '*' && i + 1 < n && s.charAt(i + 1) == '/')) {
                    if (s.charAt(i) == '\n') {
                        line++;
                    }
                    i++;
                }
                i += 2;
            } else if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '"' && s.startsWith("\"\"\"", i)) {
                code[line] = true;
                i += 3;
                while (i < n && !s.startsWith("\"\"\"", i)) {
                    if (s.charAt(i) == '\\') {
                        i++;
                    } else if (s.charAt(i) == '\n') {
                        line++;
                        code[line] = true;
                    }
                    i++;
                }
                i += 3;
            } else if (c == '"' || c == '\'') {
                code[line] = true;
                i++;
                while (i < n && s.charAt(i) != c && s.charAt(i) != '\n') {
                    if (s.charAt(i) == '\\') {
                        i++;
                    }
                    i++;
                }
                i++;
            } else {
                code[line] = true;
                i++;
            }
        }
        return code;
    }
}
