import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/**
 * javac plugin of the host port: lists every use of a host (Minecraft, NeoForge) member in our source, with its exact place, as javac resolved
 * it against the OLD host. {@code -Xplugin:HostUses <out.tsv>}. Rows: file, kind (call, ref = method reference, field, override, new), name
 * start, name end, receiver start, receiver end (-1 without one), argument ranges {@code s-e,s-e}, declaring host class, name, erased
 * descriptor. A use of our own method that overrides a host method is listed under the host method, so both keep the same name.
 */
public final class HostUses implements Plugin {
    private static final String[] HOST = {"net.minecraft.", "net.neoforged.neoforge.", "com.mojang.blaze3d.", "com.mojang.math.", "com.mojang.realmsclient."};
    private Types types;
    private Elements elements;
    private Trees trees;
    private final Map<ExecutableElement, List<ExecutableElement>> roots = new HashMap<>();

    @Override
    public String getName() {
        return "HostUses";
    }

    @Override
    public void init(JavacTask task, String... args) {
        types = task.getTypes();
        elements = task.getElements();
        trees = Trees.instance(task);
        BufferedWriter out;
        try {
            out = Files.newBufferedWriter(Path.of(args[0]));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        task.addTaskListener(new TaskListener() {
            @Override
            public void finished(TaskEvent e) {
                try {
                    if (e.getKind() == TaskEvent.Kind.ANALYZE && e.getTypeElement() != null) {
                        TreePath path = trees.getPath(e.getTypeElement());
                        if (path != null) new Scan(e.getCompilationUnit(), out).scan(path, null);
                    } else if (e.getKind() == TaskEvent.Kind.COMPILATION) {
                        out.close();
                    }
                } catch (IOException x) {
                    throw new UncheckedIOException(x);
                }
            }
        });
    }

    private static boolean host(String name) {
        for (String p : HOST) if (name.startsWith(p)) return true;
        return false;
    }

    private String binary(Element type) {
        return elements.getBinaryName((TypeElement) type).toString().replace('.', '/');
    }

    private String descriptor(TypeMirror t) {
        t = types.erasure(t);
        return switch (t.getKind()) {
            case BOOLEAN -> "Z";
            case BYTE -> "B";
            case SHORT -> "S";
            case INT -> "I";
            case LONG -> "J";
            case CHAR -> "C";
            case FLOAT -> "F";
            case DOUBLE -> "D";
            case VOID -> "V";
            case ARRAY -> "[" + descriptor(((ArrayType) t).getComponentType());
            case DECLARED -> "L" + binary(((DeclaredType) t).asElement()) + ";";
            default -> "?";
        };
    }

    private String descriptor(Element e) {
        if (!(e instanceof ExecutableElement x)) return descriptor(e.asType());
        StringBuilder sb = new StringBuilder("(");
        for (VariableElement p : x.getParameters()) sb.append(descriptor(p.asType()));
        return sb.append(')').append(e.getKind() == ElementKind.CONSTRUCTOR ? "V" : descriptor(x.getReturnType())).toString();
    }

    /** The topmost host methods {@code m} overrides (itself when it is a host method that overrides none). */
    private List<ExecutableElement> roots(ExecutableElement m) {
        List<ExecutableElement> known = roots.get(m);
        if (known != null) return known;
        List<ExecutableElement> out = new ArrayList<>();
        TypeElement owner = (TypeElement) m.getEnclosingElement();
        if (m.getKind() == ElementKind.METHOD && !m.getModifiers().contains(Modifier.STATIC) && !m.getModifiers().contains(Modifier.PRIVATE)) {
            Set<TypeElement> seen = new LinkedHashSet<>();
            supers(owner, seen);
            for (TypeElement s : seen) {
                if (!host(s.getQualifiedName().toString())) continue;
                for (Element e : s.getEnclosedElements()) {
                    if (e instanceof ExecutableElement x && x.getSimpleName().equals(m.getSimpleName()) && elements.overrides(m, x, owner)) out.add(x);
                }
            }
        }
        if (host(owner.getQualifiedName().toString())) out.add(0, m);
        roots.put(m, out);
        return out;
    }

    private void supers(TypeElement t, Set<TypeElement> seen) {
        for (TypeMirror s : types.directSupertypes(t.asType())) {
            if (s instanceof DeclaredType d && d.asElement() instanceof TypeElement e && seen.add(e)) supers(e, seen);
        }
    }

    private final class Scan extends TreePathScanner<Void, Void> {
        private final CompilationUnitTree unit;
        private final SourcePositions at = trees.getSourcePositions();
        private final BufferedWriter out;
        private final String file;
        private final CharSequence text;

        Scan(CompilationUnitTree unit, BufferedWriter out) throws IOException {
            this.unit = unit;
            this.out = out;
            this.file = unit.getSourceFile().getName().replace('\\', '/');
            this.text = unit.getSourceFile().getCharContent(true);
        }

        private void row(String kind, long start, long end, Tree receiver, List<? extends Tree> args, Element e) {
            if (start < 0 || end <= start) return;
            List<? extends Element> hosts = e instanceof ExecutableElement x ? roots(x)
                    : e.getEnclosingElement() instanceof TypeElement t && host(t.getQualifiedName().toString()) ? List.of(e) : List.of();
            if (hosts.isEmpty()) return;
            StringBuilder ranges = new StringBuilder();
            for (Tree a : args) ranges.append(ranges.isEmpty() ? "" : ",").append(at.getStartPosition(unit, a)).append('-').append(at.getEndPosition(unit, a));
            StringBuilder sb = new StringBuilder();
            sb.append(file).append('\t').append(kind).append('\t').append(start).append('\t').append(end).append('\t')
                    .append(receiver == null ? -1 : at.getStartPosition(unit, receiver)).append('\t').append(receiver == null ? -1 : at.getEndPosition(unit, receiver))
                    .append('\t').append(ranges);
            for (Element h : hosts) {
                sb.append('\t').append(binary(h.getEnclosingElement())).append('\t').append(h.getSimpleName()).append('\t').append(descriptor(h));
            }
            try {
                synchronized (out) {
                    out.write(sb.append('\n').toString());
                }
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
        }

        private void use(String kind, Tree name, List<? extends Tree> args) {
            Element e = trees.getElement(new TreePath(getCurrentPath(), name));
            if (e == null || !(e instanceof ExecutableElement) && !e.getKind().isField()) return;
            long end = at.getEndPosition(unit, name);
            int length = e.getSimpleName().length();
            if (name instanceof MemberSelectTree s) row(kind, end - length, end, s.getExpression(), args, e);
            else if (name instanceof IdentifierTree) row(kind, at.getStartPosition(unit, name), end, null, args, e);
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree t, Void v) {
            use("call", t.getMethodSelect(), t.getArguments());
            if (t.getMethodSelect() instanceof MemberSelectTree s) scan(s.getExpression(), v);
            scan(t.getTypeArguments(), v);
            return scan(t.getArguments(), v);
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree t, Void v) {
            Element e = trees.getElement(getCurrentPath());
            if (e != null && e.getKind().isField()) {
                long end = at.getEndPosition(unit, t);
                row("field", end - t.getIdentifier().length(), end, t.getExpression(), List.of(), e);
            }
            return super.visitMemberSelect(t, v);
        }

        @Override
        public Void visitIdentifier(IdentifierTree t, Void v) {
            Element e = trees.getElement(getCurrentPath());
            if (e != null && e.getKind().isField()) row("field", at.getStartPosition(unit, t), at.getEndPosition(unit, t), null, List.of(), e);
            return null;
        }

        @Override
        public Void visitMemberReference(MemberReferenceTree t, Void v) {
            Element e = trees.getElement(getCurrentPath());
            if (e instanceof ExecutableElement && t.getMode() == MemberReferenceTree.ReferenceMode.INVOKE) {
                long end = at.getEndPosition(unit, t);
                row("ref", end - t.getName().length(), end, t.getQualifierExpression(), List.of(), e);
            }
            return super.visitMemberReference(t, v);
        }

        @Override
        public Void visitNewClass(NewClassTree t, Void v) {
            Element e = trees.getElement(getCurrentPath());
            if (e instanceof ExecutableElement) row("new", at.getStartPosition(unit, t), at.getEndPosition(unit, t.getIdentifier()), null, t.getArguments(), e);
            return super.visitNewClass(t, v);
        }

        @Override
        public Void visitMethod(MethodTree t, Void v) {
            Element e = trees.getElement(getCurrentPath());
            if (e instanceof ExecutableElement && t.getReturnType() != null) {
                String name = t.getName().toString();
                int from = (int) at.getEndPosition(unit, t.getReturnType());
                while (from >= 0 && from < text.length() && !text.subSequence(from, Math.min(text.length(), from + name.length())).toString().equals(name)) from++;
                row("override", from, from + name.length(), null, t.getParameters(), e);
            }
            return super.visitMethod(t, v);
        }
    }
}
