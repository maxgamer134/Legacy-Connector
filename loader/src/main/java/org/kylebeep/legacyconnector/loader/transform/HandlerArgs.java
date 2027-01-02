package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A target parameter whose erased type stayed the same while what it holds changed: 1.19.3's {@code ClientLanguage.loadFrom(manager, List, boolean)} gets
 * the language codes where 1.19.2's got {@code LanguageInfo}s. A legacy {@code @Inject} handler that captures it would hand the 1.21.1 values to code
 * reading the old ones ({@code ClassCastException} in the mod's lambda, which failed the first client resource reload). {@code mixin-handler-args.tsv} of
 * a forward stage (target class, method name, parameter index, parameter descriptor, helper class, helper method) makes the handler start with
 * {@code arg = Helper.method(arg)}, the 1.21.1 value turned back into the old one. Applied only to the mixins of jars whose chain holds that stage, after
 * the mixin's selectors were mapped to 1.21.1 names.
 *
 * <p>A seventh column names the type 1.21.1 passes where the mod's class was renamed to a class of the layer (1.19.2's {@code CreativeModeTab}): the handler
 * takes that type, and the helper, {@code (new type)parameter}, answers the old object its code reads. These rows come before the hooks are compared with
 * 1.21.1's methods ({@link #takeHostTypes}), so that a method which changed in another way too ({@code PoseStack} to {@code GuiGraphics}) is still found. Any
 * other injector there (a {@code @Redirect} of a call of that method, a {@code @ModifyVariable} of the parameter...) gets a handler with 1.21.1's type in front
 * of the mod's ({@link LayerHandlers1201}): Mixin refuses the whole mixin class when a point is found and its handler takes another type.</p>
 */
final class HandlerArgs {
    private static final String FILE = "mixin-handler-args.tsv";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Map<String, List<String[]>> BY_SOURCE = new ConcurrentHashMap<>();

    private HandlerArgs() {}

    static List<String[]> of(String source) {
        return BY_SOURCE.computeIfAbsent(source, HandlerArgs::read);
    }

    private static List<String[]> read(String s) {
        List<String[]> out = new ArrayList<>();
        for (ForwardStage stage : ForwardStage.chainFrom(s)) {
            try (InputStream in = stage.open(FILE)) {
                if (in == null) continue;
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    String[] f = l.strip().split("\t");
                    if (f.length >= 6) out.add(f);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return List.copyOf(out);
    }

    /** Adapts the handlers of one mixin class; returns how many. */
    static int apply(ClassNode node, String source) {
        List<String[]> rows = of(source);
        if (rows.isEmpty()) return 0;
        return apply(node, rows);
    }

    /**
     * The rows with a seventh column: the handlers take 1.21.1's type, and the injectors' selectors, the targets of their {@code @At}s and the descriptors
     * of the jar's name table ({@code hints}) name it too. Returns how many handlers changed.
     */
    static int takeHostTypes(ClassNode node, String source, Map<AnnotationNode, List<String>> hints) {
        List<String[]> rows = new ArrayList<>();
        for (String[] r : of(source)) if (r.length > 6) rows.add(r);
        if (rows.isEmpty()) return 0;
        int n = apply(node, rows);
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return n;
        List<String> targets = targets(mixin);
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : node.methods) {
            String[] named = null;
            for (String[] r : rows) {
                if (!targets.contains(r[0])) continue;
                for (List<AnnotationNode> l : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                    if (l != null) for (AnnotationNode a : l) if (nameHostType(a, r, hints.get(a))) named = r;
                }
            }
            if (named == null || named.length < 9 || m.instructions.size() == 0) continue;
            if (find(m.visibleAnnotations, INJECT) != null || find(m.invisibleAnnotations, INJECT) != null) continue;
            // a point that still names the old type is a call the game does not make: its handler takes what the layer's own code passes there
            if (pointNames(m.visibleAnnotations, named[3]) || pointNames(m.invisibleAnnotations, named[3])) continue;
            String layer = Type.getType(named[3]).getInternalName(), host = Type.getType(named[6]).getInternalName();
            MethodNode bridge = LayerHandlers1201.bridge(node, m,
                    new CoremodHookBridges1201.Conversion(layer, host, named[7], "legacyOf", named[7], "modernOf"), named[8]);
            if (bridge != null) added.add(bridge);
        }
        node.methods.addAll(added);
        return n + added.size();
    }

    /** Whether the target of an {@code @At} below one of these annotations names the type. */
    private static boolean pointNames(List<AnnotationNode> annotations, String type) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
                Object value = a.values.get(i + 1);
                if ("target".equals(a.values.get(i)) && value instanceof String s && s.contains(type)) return true;
                List<AnnotationNode> inner = new ArrayList<>();
                for (Object o : value instanceof List<?> l ? l : List.of(value)) if (o instanceof AnnotationNode n) inner.add(n);
                if (pointNames(inner, type)) return true;
            }
        }
        return false;
    }

    /** Writes 1.21.1's type into what names the row's method; whether anything does. */
    private static boolean nameHostType(AnnotationNode a, String[] r, List<String> hint) {
        if (a.values == null) return false;
        boolean names = false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            Object value = a.values.get(i + 1);
            if ("method".equals(a.values.get(i)) && value instanceof List<?> l) {
                List<Object> selectors = new ArrayList<>(l);
                for (int j = 0; j < selectors.size(); j++) {
                    String s = String.valueOf(selectors.get(j));
                    if (!r[1].equals(selectorName(s))) continue;
                    names = true;
                    selectors.set(j, s.replace(r[3], r[6]));
                    if (hint != null && j < hint.size() && hint.get(j) != null) hint.set(j, hint.get(j).replace(r[3], r[6]));
                }
                a.values.set(i + 1, selectors);
            } else if ("target".equals(a.values.get(i)) && value instanceof String s && s.startsWith("L" + r[0] + ";" + r[1] + "(")) {
                a.values.set(i + 1, s.replace(r[3], r[6]));
                names = true;
            } else {
                for (Object o : value instanceof List<?> l ? l : List.of(value)) if (o instanceof AnnotationNode inner) names |= nameHostType(inner, r, null);
            }
        }
        return names;
    }

    static int apply(ClassNode node, List<String[]> rows) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return 0;
        List<String> targets = targets(mixin);
        int n = 0;
        for (MethodNode m : node.methods) {
            AnnotationNode inject = find(m.visibleAnnotations, INJECT);
            if (inject == null) inject = find(m.invisibleAnnotations, INJECT);
            if (inject == null || m.instructions == null || m.instructions.size() == 0) continue;
            List<String> names = selectorNames(inject);
            Type[] args = Type.getArgumentTypes(m.desc);
            InsnList heads = new InsnList();
            for (String[] r : rows) {
                if (!targets.contains(r[0]) || !names.contains(r[1])) continue;
                int index = Integer.parseInt(r[2]);
                if (index >= args.length || !args[index].getDescriptor().equals(r[3])) continue;
                int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
                for (int i = 0; i < index; i++) slot += args[i].getSize();
                String host = r.length > 6 ? r[6] : r[3];
                if (r.length > 6) {
                    args[index] = Type.getType(host);
                    m.desc = Type.getMethodDescriptor(Type.getReturnType(m.desc), args);
                    m.signature = null;
                }
                heads.add(new VarInsnNode(Opcodes.ALOAD, slot));
                heads.add(new MethodInsnNode(Opcodes.INVOKESTATIC, r[4], r[5], "(" + host + ")" + r[3], false));
                heads.add(new VarInsnNode(Opcodes.ASTORE, slot));
                n++;
            }
            m.instructions.insert(heads);
        }
        return n;
    }

    /** The method names an injector selects ({@code "name"}, {@code "name(desc)"}, {@code "Lowner;name(desc)"}). */
    static List<String> selectorNames(AnnotationNode a) {
        List<String> out = new ArrayList<>();
        if (a.values == null) return out;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"method".equals(a.values.get(i)) || !(a.values.get(i + 1) instanceof List<?> list)) continue;
            for (Object o : list) out.add(selectorName(String.valueOf(o)));
        }
        return out;
    }

    private static String selectorName(String s) {
        int paren = s.indexOf('(');
        String head = paren >= 0 ? s.substring(0, paren) : s;
        int semi = head.indexOf(';');
        return head.startsWith("L") && semi >= 0 ? head.substring(semi + 1) : head;
    }

    private static List<String> targets(AnnotationNode mixin) {
        List<String> out = new ArrayList<>();
        if (mixin.values == null) return out;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            String key = (String) mixin.values.get(i);
            if (!(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            for (Object o : list) {
                if (o instanceof Type ty) out.add(ty.getInternalName());
                else if (key.equals("targets")) out.add(String.valueOf(o).replace('.', '/'));
            }
        }
        return out;
    }

    private static AnnotationNode find(List<AnnotationNode> list, String desc) {
        if (list == null) return null;
        for (AnnotationNode a : list) if (desc.equals(a.desc)) return a;
        return null;
    }
}
