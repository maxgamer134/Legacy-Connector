package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
 * takes that type, and the helper, {@code (new type)parameter}, answers the old object its code reads.</p>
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
            for (Object o : list) {
                String s = String.valueOf(o);
                int paren = s.indexOf('(');
                String head = paren >= 0 ? s.substring(0, paren) : s;
                int semi = head.indexOf(';');
                if (head.startsWith("L") && semi >= 0) head = head.substring(semi + 1);
                out.add(head);
            }
        }
        return out;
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
