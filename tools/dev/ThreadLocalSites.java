import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import com.sun.source.util.TreeScanner;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import javax.tools.Diagnostic;
import javax.tools.ToolProvider;

/** JDK 21, parse only: no mod jars or game classpath. See Development.md for the report format. */
public class ThreadLocalSites {
    private static final Set<String> TYPES = new HashSet<>(List.of(
            "ThreadLocal", "InheritableThreadLocal", "WorldLocal", "ThreadRegion"));
    private static final Pattern SCALAR = Pattern.compile(
            "(?:java[.]lang[.])?(?:Boolean|Byte|Character|Short|Integer|Long|Float|Double|String)(?:\\[\\])*|(?:boolean|byte|char|short|int|long|float|double)(?:\\[\\])+");

    private static String simple(Tree type) {
        if (type instanceof ParameterizedTypeTree p) return simple(p.getType());
        if (type instanceof AnnotatedTypeTree a) return simple(a.getUnderlyingType());
        if (type instanceof MemberSelectTree m) return m.getIdentifier().toString();
        return type == null ? "" : type.toString();
    }

    // A record, closure, collection, erased type or alias may retain an object indirectly.
    // Only exclude closed scalar payloads, never infer safety from a missing same-file write.
    private static String risk(Tree type) {
        if (type instanceof ParameterizedTypeTree p && simple(p).equals("ThreadLocal")
                && p.getTypeArguments().size() == 1 && SCALAR.matcher(p.getTypeArguments().getFirst().toString()).matches())
            return "scalar";
        return "candidate";
    }

    private static class Sites extends TreePathScanner<Void, Void> {
        final Trees trees;
        final CompilationUnitTree unit;
        final String file;
        final Pattern names;

        Sites(Trees trees, CompilationUnitTree unit, Pattern names) {
            this.trees = trees;
            this.unit = unit;
            this.names = names;
            file = Path.of("").toAbsolutePath().relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\', '/');
        }

        void emit(Tree node, String kind, String name, Tree type) {
            long offset = trees.getSourcePositions().getStartPosition(unit, node);
            String payload = type == null ? "inferred" : type.toString().replaceAll("\\s+", " ");
            System.out.println(String.join("\t", file, Long.toString(unit.getLineMap().getLineNumber(offset)),
                    Long.toString(unit.getLineMap().getColumnNumber(offset)), kind, name, payload, risk(type)));
        }

        @Override public Void visitVariable(VariableTree v, Void unused) {
            Tree type = v.getType();
            if (type != null && names.matcher(type.toString()).find()) {
                Tree parent = getCurrentPath().getParentPath().getLeaf();
                emit(v, parent instanceof ClassTree ? "field" : "binding", v.getName().toString(), type);
            }
            return super.visitVariable(v, unused);
        }

        void creation(Tree node, String name, Tree type) {
            Tree parent = getCurrentPath().getParentPath().getLeaf();
            if (parent instanceof VariableTree v && v.getType() != null && TYPES.contains(simple(v.getType())))
                type = v.getType();
            emit(node, "creation", name, type);
        }

        @Override public Void visitNewClass(NewClassTree n, Void unused) {
            if (TYPES.contains(simple(n.getIdentifier()))) creation(n, simple(n.getIdentifier()), n.getIdentifier());
            return super.visitNewClass(n, unused);
        }

        static boolean importsFactory(ImportTree imp) {
            return imp.isStatic() && imp.getQualifiedIdentifier() instanceof MemberSelectTree member
                    && TYPES.contains(simple(member.getExpression()))
                    && (member.getIdentifier().contentEquals("withInitial") || member.getIdentifier().contentEquals("*"));
        }

        @Override public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
            Tree method = call.getMethodSelect();
            if (method instanceof MemberSelectTree m && m.getIdentifier().contentEquals("withInitial")
                    && TYPES.contains(simple(m.getExpression()))
                    || method instanceof IdentifierTree id && id.getName().contentEquals("withInitial")
                    && unit.getImports().stream().anyMatch(Sites::importsFactory)) {
                creation(call, "withInitial", null);
            }
            return super.visitMethodInvocation(call, unused);
        }

        @Override public Void visitMemberReference(MemberReferenceTree ref, Void unused) {
            if (TYPES.contains(simple(ref.getQualifierExpression())) && (ref.getMode() == MemberReferenceTree.ReferenceMode.NEW
                    || ref.getName().contentEquals("withInitial"))) creation(ref, ref.toString(), null);
            return super.visitMemberReference(ref, unused);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) throw new IllegalArgumentException("Supply Java source roots");
        var files = new TreeSet<Path>();
        for (String root : args) try (var paths = Files.walk(Path.of(root))) {
            paths.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
        }
        if (files.isEmpty()) throw new IllegalArgumentException("No Java sources found");
        var compiler = ToolProvider.getSystemJavaCompiler();
        try (var manager = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, manager, diagnostic -> {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new IllegalArgumentException(diagnostic.toString());
            }, List.of("-proc:none"), null, manager.getJavaFileObjectsFromPaths(files));
            var trees = Trees.instance(task);
            var units = new ArrayList<CompilationUnitTree>();
            var subclasses = new HashMap<String, Set<String>>();
            var hierarchy = new TreeScanner<Void, Void>() {
                @Override public Void visitClass(ClassTree c, Void unused) {
                    if (c.getExtendsClause() != null && !c.getSimpleName().isEmpty())
                        subclasses.computeIfAbsent(simple(c.getExtendsClause()), k -> new HashSet<>()).add(c.getSimpleName().toString());
                    return super.visitClass(c, unused);
                }
            };
            for (var unit : task.parse()) {
                units.add(unit);
                hierarchy.scan(unit, null);
            }
            var pending = new ArrayDeque<>(TYPES);
            while (!pending.isEmpty()) {
                for (String child : subclasses.getOrDefault(pending.remove(), Set.of()))
                    if (TYPES.add(child)) pending.add(child);
            }
            Pattern names = Pattern.compile("(?<![\\w$])(?:" + String.join("|", TYPES.stream().map(Pattern::quote).toList()) + ")(?![\\w$])");
            System.out.println("file\tline\tcolumn\tkind\tname\ttype\trisk");
            for (var unit : units) new Sites(trees, unit, names).scan(unit, null);
        }
    }
}
