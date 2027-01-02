package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A constructor injector whose place 1.21.1 moved in front of {@code this()} or {@code super()} (porting_lib redirects the {@code CollisionContext.of(entity)}
 * of ClipContext's constructor, which calls {@code this(..)} with it now). Mixin takes only a static handler there and fails the whole mixin otherwise. A
 * handler that does not use {@code this} is made static; one that does cannot run there and its injection is left out. The places are in
 * {@code mixin/ctor-presuper.tsv} (tools/dev/gen_ctor_presuper.py).
 */
public final class ConstructorPreSuper {
    /** One constructor: its descriptor and what stands before its delegating call ({@code m owner.name desc}, {@code f owner.name}, {@code n owner}, {@code c value}). */
    private record Ctor(String desc, Set<String> before) {}

    private static final Map<String, List<Ctor>> TABLE = load();
    private static final Pattern MEMBER = Pattern.compile("^L([^;]+);([^(:]+)([(:].*)$");

    private ConstructorPreSuper() {}

    private static Map<String, List<Ctor>> load() {
        Map<String, List<Ctor>> out = new HashMap<>();
        try (InputStream in = ConstructorPreSuper.class.getResourceAsStream("/legacyconnector/mixin/ctor-presuper.tsv")) {
            if (in == null) throw new IllegalStateException("ctor-presuper.tsv is missing");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.strip().split("\t");
                out.computeIfAbsent(f[0], k -> new ArrayList<>()).add(new Ctor(f[1], Set.copyOf(List.of(f).subList(3, f.length))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    /** Returns how many handlers changed. */
    public static int apply(ClassNode node, List<String> targets, List<String> notes) {
        if (targets.stream().noneMatch(TABLE::containsKey) || (node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) continue;
            AnnotationNode injector = injector(m.visibleAnnotations);
            List<AnnotationNode> list = m.visibleAnnotations;
            if (injector == null) {
                injector = injector(m.invisibleAnnotations);
                list = m.invisibleAnnotations;
            }
            if (injector == null) continue;
            String place = placeBeforeSuper(injector, targets);
            if (place == null) continue;
            changed++;
            if (InjectionRepair.readsThis(m)) {
                list.remove(injector);
                // a plain method of the mixin now, which nothing calls
                m.access = m.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PRIVATE;
                notes.add("Mixin " + node.name + "." + m.name + ": injection dropped, " + place + " comes before this()/super() in 1.21.1's constructor, where "
                        + "the handler's use of this is not possible");
            } else {
                InjectionRepair.makeStatic(m);
                notes.add("Mixin " + node.name + "." + m.name + ": the handler is static, as " + place + " comes before this()/super() in 1.21.1's constructor");
            }
        }
        return changed;
    }

    private static AnnotationNode injector(List<AnnotationNode> annotations) {
        if (annotations != null) for (AnnotationNode a : annotations) if (InjectorCopy.isInjector(a)) return a;
        return null;
    }

    /** What the injector stands at, when a constructor it names has that before its delegating call; else null. */
    private static String placeBeforeSuper(AnnotationNode injector, List<String> targets) {
        List<String> places = new ArrayList<>();
        for (AnnotationNode at : annotations(value(injector, "at"))) {
            String point = String.valueOf(value(at, "value")), target = (String) value(at, "target");
            if (target != null && (point.equals("INVOKE") || point.equals("INVOKE_ASSIGN") || point.equals("FIELD") || point.equals("NEW"))) places.add(point.equals("NEW")
                    ? "n " + constructed(target) : member(target));
            if (point.equals("CONSTANT") && value(at, "args") instanceof List<?> args) {
                for (Object arg : args) {
                    String s = String.valueOf(arg);
                    int eq = s.indexOf('=');
                    if (eq > 0 && s.substring(0, eq).endsWith("Value")) places.add("c " + s.substring(eq + 1));
                }
            }
        }
        for (AnnotationNode constant : annotations(value(injector, "constant"))) {
            if (constant.values == null) continue;
            for (int i = 0; i + 1 < constant.values.size(); i += 2) {
                if (String.valueOf(constant.values.get(i)).endsWith("Value")) places.add("c " + constant.values.get(i + 1));
            }
        }
        places.remove(null);
        if (places.isEmpty() || !(value(injector, "method") instanceof List<?> methods)) return null;
        for (Object selector : methods) {
            String s = String.valueOf(selector);
            for (String target : targets) {
                String name = s.startsWith("L" + target + ";") ? s.substring(target.length() + 2) : s;
                if (!name.equals("<init>") && !name.startsWith("<init>(")) continue;
                String desc = name.substring("<init>".length());
                for (Ctor ctor : TABLE.getOrDefault(target, List.of())) {
                    if (!desc.isEmpty() && !desc.equals(ctor.desc())) continue;
                    for (String place : places) if (ctor.before().contains(place)) return place.substring(2);
                }
            }
        }
        return null;
    }

    private static String member(String target) {
        Matcher m = MEMBER.matcher(target);
        if (!m.matches()) return null;
        return m.group(3).startsWith("(") ? "m " + m.group(1) + "." + m.group(2) + m.group(3) : "f " + m.group(1) + "." + m.group(2);
    }

    /** The class an {@code @At("NEW")} names, in any of Mixin's three spellings. */
    private static String constructed(String target) {
        String s = target.startsWith("(") ? target.substring(target.indexOf(')') + 1) : target;
        return s.startsWith("L") && s.endsWith(";") ? s.substring(1, s.length() - 1) : s.replace('.', '/');
    }

    private static List<AnnotationNode> annotations(Object value) {
        if (value instanceof AnnotationNode a) return List.of(a);
        List<AnnotationNode> out = new ArrayList<>();
        if (value instanceof List<?> l) for (Object o : l) if (o instanceof AnnotationNode a) out.add(a);
        return out;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }
}
