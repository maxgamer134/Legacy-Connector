package org.kylebeep.legacyconnector.mixinplugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

/**
 * Stack map frames that chop locals, written out as full frames before a translated mod's mixins apply to a class, in the target node and in the
 * copy of its frames Mixin keeps.
 *
 * <p>Mixin's local capture (LocalCapture, {@code Locals.getLocalsAt}) shrinks the frame at a CHOP frame by the frame's whole size (at least the
 * method's argument slots) instead of by the number of chopped locals, so every local declared before the chop but still in scope after it went
 * missing: a hook captured after a short loop at the end of a method (Iceberg's tooltip post hook at {@code popPose}, after the image loop of
 * {@code GuiGraphics.renderTooltipInternal}) failed with "LVT has incompatible changes" and was skipped. A full frame names its locals, which
 * Mixin reads correctly. The class gets new frames when it is written anyway, so the rewrite changes nothing else.
 *
 * <p>Only the methods in which a translated mixin reads locals are touched ({@link #capturing}): a native mod's mixin finds its variable by counting the
 * locals Mixin reports ({@code @ModifyVariable} without an index, {@code @Local(ordinal = n)}), so its methods must look as they do without the layer.
 */
final class LocalCaptureFrames {
    private LocalCaptureFrames() {}

    /** Selects every method: a selector of {@link #capturing} that is not a plain method name. */
    static final String ANY = "*";

    private static final String MIXIN_ANNOTATIONS = "Lorg/spongepowered/asm/mixin/injection/";
    private static final String SUGAR_LOCAL = "Lcom/llamalad7/mixinextras/sugar/Local;";
    private static final String DEFINITION = "Lcom/llamalad7/mixinextras/expression/Definition";

    /**
     * The names of the target methods in which the mixin's handlers read local variables: a {@code locals} capture, {@code @ModifyVariable}, or
     * MixinExtras' {@code @Local} and expressions. {@link #ANY} stands for a selector that is a pattern.
     */
    static Set<String> capturing(ClassNode mixin) {
        Set<String> out = new HashSet<>();
        if (mixin == null || mixin.methods == null) return out;
        for (MethodNode handler : mixin.methods) {
            List<AnnotationNode> annotations = HandlerAnnotations.of(handler);
            boolean reads = sugarLocal(handler.visibleParameterAnnotations) || sugarLocal(handler.invisibleParameterAnnotations);
            for (AnnotationNode a : annotations) {
                reads |= a.desc.equals(SUGAR_LOCAL) || a.desc.equals(MIXIN_ANNOTATIONS + "ModifyVariable;") || a.desc.startsWith(DEFINITION) || value(a, "locals") != null;
            }
            if (!reads) continue;
            for (AnnotationNode a : annotations) {
                Object methods = value(a, "method");
                if (methods instanceof List<?> l) for (Object selector : l) out.add(methodName(String.valueOf(selector)));
                else if (methods != null) out.add(methodName(methods.toString()));
                if (value(a, "target") instanceof List<?> l && !l.isEmpty()) out.add(ANY);
            }
        }
        return out;
    }

    private static boolean sugarLocal(List<AnnotationNode>[] parameters) {
        if (parameters == null) return false;
        for (List<AnnotationNode> of : parameters) if (of != null) for (AnnotationNode a : of) if (a.desc.equals(SUGAR_LOCAL)) return true;
        return false;
    }

    private static String methodName(String selector) {
        String s = selector.replace(" ", "");
        int semi = s.indexOf(';');
        int paren = s.indexOf('(');
        if (s.startsWith("L") && semi > 0 && (paren < 0 || semi < paren)) {
            s = s.substring(semi + 1);
            paren = s.indexOf('(');
        }
        if (paren >= 0) s = s.substring(0, paren);
        return s.matches("[\\w$]+|<init>|<clinit>") ? s : ANY;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static boolean selected(Set<String> names, MethodNode method) {
        return names.contains(method.name) || names.contains(ANY);
    }

    /** Before the mixins of a class apply: the methods named in {@code names} show Mixin every local in scope, the others stay as they are. */
    static void prepare(ClassInfo info, ClassNode owner, Set<String> names) throws ReflectiveOperationException {
        if (names.isEmpty()) return;
        fullChops(owner, names);
        refreshChops(info, owner, names);
    }

    static List<MethodNode> fullChops(ClassNode owner) {
        return fullChops(owner, Set.of(ANY));
    }

    /** Rewrites every CHOP frame of the class's methods in {@code names} as the equivalent full frame; returns the methods changed. */
    static List<MethodNode> fullChops(ClassNode owner, Set<String> names) {
        List<MethodNode> changed = new ArrayList<>();
        for (MethodNode method : owner.methods) {
            if (!selected(names, method)) continue;
            if (method.instructions == null || method.instructions.size() == 0) continue;
            if (fullChops(owner.name, method)) changed.add(method);
        }
        return changed;
    }

    static boolean fullChops(String owner, MethodNode method) {
        List<Object> locals = initialLocals(owner, method);
        boolean changed = false;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof FrameNode frame)) continue;
            switch (frame.type) {
                case Opcodes.F_NEW, Opcodes.F_FULL -> locals = new ArrayList<>(frame.local == null ? List.of() : frame.local);
                case Opcodes.F_APPEND -> locals.addAll(frame.local);
                case Opcodes.F_CHOP -> {
                    int chopped = frame.local == null ? 0 : frame.local.size();
                    for (int i = 0; i < chopped && !locals.isEmpty(); i++) locals.remove(locals.size() - 1);
                    FrameNode full = new FrameNode(Opcodes.F_FULL, locals.size(), locals.toArray(), 0, new Object[0]);
                    method.instructions.set(frame, full);
                    insn = full;
                    changed = true;
                }
                default -> {
                    // F_SAME, F_SAME1: the locals stay as they are
                }
            }
        }
        return changed;
    }

    /** The frame a method starts with: {@code this} (unless static) and its parameters, one entry per variable as frames list them. */
    static List<Object> initialLocals(String owner, MethodNode method) {
        List<Object> locals = new ArrayList<>();
        if ((method.access & Opcodes.ACC_STATIC) == 0) locals.add("<init>".equals(method.name) ? Opcodes.UNINITIALIZED_THIS : owner);
        for (Type t : Type.getArgumentTypes(method.desc)) {
            switch (t.getSort()) {
                case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> locals.add(Opcodes.INTEGER);
                case Type.FLOAT -> locals.add(Opcodes.FLOAT);
                case Type.LONG -> locals.add(Opcodes.LONG);
                case Type.DOUBLE -> locals.add(Opcodes.DOUBLE);
                case Type.ARRAY -> locals.add(t.getDescriptor());
                default -> locals.add(t.getInternalName());
            }
        }
        return locals;
    }

    /**
     * Mixin keeps a copy of each method's frames in the class's {@link ClassInfo}, read from the class as compiled (with its CHOP frames), and
     * prefers it to the frames of the node it transforms (expanded frames, as ModLauncher reads it, or the full frames of {@link #fullChops}).
     * Every method in {@code names} whose kept frames chop is re-read from the node; returns how many.
     *
     * <p>An expanded frame ({@code F_NEW}) is kept as {@code F_FULL}: both list every local, but only at a full frame does Mixin forget the locals
     * that ended before it. Kept as {@code F_NEW}, the locals of an earlier branch came back later in the method (LivingEntity.travel: the floats of
     * the water branch at the ground friction), and a hook that needs exactly one variable of a type found several.
     */
    static int refreshChops(ClassInfo info, ClassNode owner, Set<String> names) throws ReflectiveOperationException {
        java.lang.reflect.Field frames = ClassInfo.Method.class.getDeclaredField("frames");
        frames.setAccessible(true);
        java.lang.reflect.Method gather = ClassInfo.Method.class.getDeclaredMethod("gatherFrames", MethodNode.class);
        gather.setAccessible(true);
        int refreshed = 0;
        for (MethodNode method : owner.methods) {
            if (!selected(names, method) || method.instructions == null || method.instructions.size() == 0) continue;
            ClassInfo.Method record = info.findMethod(method, ClassInfo.INCLUDE_ALL);
            if (record == null) continue;
            @SuppressWarnings("unchecked")
            List<Object> kept = (List<Object>) frames.get(record);
            boolean chops = false;
            for (Object frame : kept) if (frame instanceof ClassInfo.FrameData data && data.type == Opcodes.F_CHOP) chops = true;
            if (!chops) continue;
            List<?> fresh = (List<?>) gather.invoke(record, framesOnly(method));
            kept.clear();
            kept.addAll(fresh);
            refreshed++;
        }
        return refreshed;
    }

    /** A method with the same signature that holds only the frames of {@code method}, expanded ones as full ones. */
    static MethodNode framesOnly(MethodNode method) {
        MethodNode out = new MethodNode(method.access, method.name, method.desc, null, null);
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof FrameNode frame)) continue;
            FrameNode copy = new FrameNode(Opcodes.F_SAME, 0, null, 0, null);
            copy.type = frame.type == Opcodes.F_NEW ? Opcodes.F_FULL : frame.type;
            copy.local = frame.local;
            copy.stack = frame.stack;
            out.instructions.add(copy);
        }
        return out;
    }
}
