package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.objectweb.asm.tree.analysis.Frame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Code a coremod put at the start of a Minecraft method, before its returns, or both, run at the same places of the shim method that models it: in a mixin of
 * the coremod's jar ({@code <Class>Ends}, beside {@link CoremodAdditionMixins}'s), so no place has to be written per method and a method no coremod changed
 * has no code for it at all. The transformer's instructions are copied with their constants and their object, so any shape of hook works.
 *
 * <p>The places the run time has in the modern game stay first: the copied code asks {@code CoremodShimPlaces.open} and does nothing when one of them (or
 * the modern game itself) has the hook, which would otherwise run twice.
 *
 * <p>Only a change that is exactly such insertions is taken; everything else ({@link #find}'s reasons) is left to the hook places, as before.
 */
final class CoremodMethodEnds {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    static final String PLACES = "org/kylebeep/legacyconnector/v1_7_10/bridge/CoremodShimPlaces";
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String CIR = "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable";
    private static final List<String> GAME = List.of("net/minecraft/", "net/minecraftforge/", "cpw/mods/", "java/", "javax/", "com/mojang/", "com/google/", "org/lwjgl/",
            "org/apache/", "it/unimi/", "io/netty/", "gnu/trove/");

    private CoremodMethodEnds() {}

    /** One changed method: the handlers for its start and its returns (either may be null). */
    record Ends(MethodNode method, MethodNode head, MethodNode tail) {}

    /**
     * The mixin for one change, or null without such insertions. {@code declares}: the shim class declares exactly this method, static or not as given by the
     * descriptor's prefix {@code "static "}; {@code selector}: {@link CoremodInPlaceSwaps#selector}; {@code swapped}: methods a swap takes ({@code name+desc}).
     */
    static ClassNode mixin(ClassNode before, ClassNode after, String pkg, Predicate<String> declares, Function<String, String> selector, Set<String> swapped, String transformer) {
        if ((before.access & Opcodes.ACC_INTERFACE) != 0) return null;
        List<String> why = new ArrayList<>();
        List<Ends> found = find(before, after, m -> !swapped.contains(m.name + m.desc)
                && declares.test(((m.access & Opcodes.ACC_STATIC) != 0 ? "static " : "") + selector.apply(m.name + m.desc)), selector, why);
        if (!why.isEmpty()) LOG.debug("Legacy Connector: coremod transformer {}, class {}: not only code at the start and the returns: {}", transformer, before.name, why);
        if (found.isEmpty()) return null;
        ClassNode mixin = new ClassNode();
        mixin.version = Opcodes.V1_6;
        mixin.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER;
        mixin.name = pkg + before.name.substring(before.name.lastIndexOf('/') + 1).replace('$', '_') + "Ends";
        mixin.superName = "java/lang/Object";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(before.name)))));
        mixin.invisibleAnnotations = new ArrayList<>(List.of(target));
        for (Ends e : found) {
            if (e.head != null) mixin.methods.add(e.head);
            if (e.tail != null) mixin.methods.add(e.tail);
        }
        return mixin;
    }

    /** The methods {@code wanted} whose change is code at the start and before every return, nothing else; {@code why} gets the reason for each other one. */
    static List<Ends> find(ClassNode before, ClassNode after, Predicate<MethodNode> wanted, Function<String, String> selector, List<String> why) {
        List<Ends> out = new ArrayList<>();
        Map<String, MethodNode> old = new HashMap<>();
        for (MethodNode m : before.methods) old.put(m.name + m.desc, m);
        List<CoremodHookDiscovery.Hook> hooks = null;
        for (MethodNode a : after.methods) {
            MethodNode b = old.get(a.name + a.desc);
            if (b == null || a.name.startsWith("<") || ((a.access | b.access) & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0
                    || ((a.access ^ b.access) & Opcodes.ACC_STATIC) != 0) continue;
            Code was = new Code(b), now = new Code(a);
            if (now.insns.size() <= was.insns.size() || !wanted.test(a)) continue;
            List<int[]> splits = a.tryCatchBlocks.size() == b.tryCatchBlocks.size() ? splits(was, now) : List.of();
            if (splits.isEmpty()) {
                why.add(a.name + a.desc + " (changed inside)");
                continue;
            }
            if (hooks == null) hooks = CoremodHookDiscovery.hooks(before, after);
            String reason = null;
            boolean found = false;
            // code that starts or ends like the method can be told apart from it in more than one way: only one of them is whole statements
            for (int[] split : splits) {
                int first = was.returns().get(0) + split[0];
                List<AbstractInsnNode> headCode = now.insns.subList(0, split[0]), tailCode = now.insns.subList(first, first + split[1]);
                if (!callsMod(headCode) && !callsMod(tailCode)) continue;
                String site = before.name + "." + a.name + a.desc + "#";
                try {
                    MethodNode head = headCode.isEmpty() ? null : handler(before.name, a, b, now, 0, split[0], false, spec(hooks, site, headCode, tailCode, false), selector, out.size());
                    MethodNode tail = tailCode.isEmpty() ? null : handler(before.name, a, b, now, first, split[1], true, spec(hooks, site, tailCode, headCode, true), selector, out.size());
                    out.add(new Ends(a, head, tail));
                    found = true;
                    break;
                } catch (Unfit e) {
                    reason = e.getMessage();
                }
            }
            if (!found && reason != null) why.add(a.name + a.desc + " (" + reason + ")");
        }
        return out;
    }

    /** Why inserted code cannot run in a handler. */
    private static final class Unfit extends Exception {
        Unfit(String message) {
            super(message, null, false, false);
        }
    }

    /** The instructions of a method that execute, and where its labels point among them. */
    private static final class Code {
        final List<AbstractInsnNode> insns = new ArrayList<>();
        final Map<LabelNode, Integer> labels = new HashMap<>();

        Code(MethodNode m) {
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof LabelNode l) labels.put(l, insns.size());
                else if (i.getOpcode() >= 0) insns.add(i);
            }
        }

        List<Integer> returns() {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < insns.size(); i++) if (isReturn(insns.get(i))) out.add(i);
            return out;
        }
    }

    private static boolean isReturn(AbstractInsnNode i) {
        return i.getOpcode() >= Opcodes.IRETURN && i.getOpcode() <= Opcodes.RETURN;
    }

    /** How many instructions were put at the start and before each return, each way the change can be read; none when it is another one. */
    private static List<int[]> splits(Code was, Code now) {
        int returns = was.returns().size(), added = now.insns.size() - was.insns.size();
        List<int[]> out = new ArrayList<>();
        if (returns == 0) return out;
        for (int tail = added / returns; tail >= 0; tail--) {
            int head = added - returns * tail;
            if (matches(was, now, head, tail)) out.add(new int[] {head, tail});
        }
        return out;
    }

    private static boolean matches(Code was, Code now, int head, int tail) {
        int[] moved = new int[was.insns.size() + 1]; // where each instruction starts now, a return with the code put before it
        int at = head, first = -1;
        for (int i = 0; i < was.insns.size(); i++) {
            moved[i] = at;
            AbstractInsnNode b = was.insns.get(i);
            if (isReturn(b)) {
                if (first < 0) first = at;
                else for (int k = 0; k < tail; k++) if (!CoremodConstructorTails.same(now.insns.get(first + k), now.insns.get(at + k))) return false;
                at += tail;
            }
            if (!CoremodConstructorTails.same(b, now.insns.get(at++))) return false;
        }
        moved[was.insns.size()] = at;
        // a jump of the method that goes past the inserted code, or into it, is another change
        for (int i = 0; i < was.insns.size(); i++) {
            if (!(was.insns.get(i) instanceof JumpInsnNode b)) continue;
            JumpInsnNode a = (JumpInsnNode) now.insns.get(moved[i]);
            Integer to = was.labels.get(b.label), goes = now.labels.get(a.label);
            if (to == null || goes == null || moved[to] != goes) return false;
        }
        return true;
    }

    /** Whether the code reaches a class that is neither the game's nor a library's: other insertions are repairs of the old game. */
    private static boolean callsMod(List<AbstractInsnNode> code) {
        for (AbstractInsnNode i : code) {
            String owner = i instanceof MethodInsnNode m ? m.owner : i instanceof FieldInsnNode f ? f.owner : null;
            if (owner != null && !owner.startsWith("[") && GAME.stream().noneMatch(owner::startsWith) && owner.indexOf('/') > 0) return true;
        }
        return false;
    }

    /**
     * The hooks this code calls as the hook list names them, for {@code CoremodShimPlaces}: lines of place, owner, name and descriptor. In Base64, because the
     * translation of the mod's jar renames Minecraft's names in strings.
     */
    private static String spec(List<CoremodHookDiscovery.Hook> hooks, String site, List<AbstractInsnNode> code, List<AbstractInsnNode> other, boolean tail) {
        String text = hooks.stream().filter(h -> h.site().startsWith(site) && calls(code, h)
                && (!calls(other, h) || h.site().replaceFirst("@\\d+$", "").endsWith("#tail") == tail))
                .map(h -> h.site().replaceFirst("@\\d+$", "") + "\t" + h.owner() + "\t" + h.name() + "\t" + h.desc()).distinct().collect(Collectors.joining("\n"));
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean calls(List<AbstractInsnNode> code, CoremodHookDiscovery.Hook h) {
        for (AbstractInsnNode i : code) if (i instanceof MethodInsnNode m && m.owner.equals(h.owner()) && m.name.equals(h.name()) && m.desc.equals(h.desc())) return true;
        return false;
    }

    /**
     * The injection handler with the inserted code: {@code if (open) try { code } catch (Throwable) { failed }}. At the start a return of the code ends the
     * method with its value; before the returns the code finds the value on the stack, as it did, and what it leaves there is the answer.
     */
    private static MethodNode handler(String owner, MethodNode a, MethodNode b, Code now, int from, int count, boolean tail, String spec, Function<String, String> selector, int n)
            throws Unfit {
        boolean isStatic = (a.access & Opcodes.ACC_STATIC) != 0;
        Type result = Type.getReturnType(a.desc);
        boolean isVoid = result.getSort() == Type.VOID;
        int slots = isStatic ? 0 : 1;
        for (Type t : Type.getArgumentTypes(a.desc)) slots += t.getSize();
        String info = isVoid ? CI : CIR;
        String desc = a.desc.substring(0, a.desc.indexOf(')')) + "L" + info + ";)V";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), (tail ? "mcc$tail$" : "mcc$head$") + n + "$" + a.name, desc, null, null);
        LabelNode start = new LabelNode(), end = new LabelNode(), failed = new LabelNode(), done = new LabelNode();
        InsnList code = h.instructions;
        code.add(new LdcInsnNode(spec));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLACES, "open", "(Ljava/lang/String;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFEQ, done));
        code.add(start);
        if (tail && !isVoid) {
            code.add(new VarInsnNode(Opcodes.ALOAD, slots));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CIR, "getReturnValue", "()Ljava/lang/Object;", false));
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, CoremodConstructorTails.boxed(result)));
            CoremodConstructorTails.unbox(h, result);
        }
        LabelNode[] places = new LabelNode[count + 1];
        for (int i = 0; i <= count; i++) places[i] = new LabelNode();
        int locals = slots + 1;
        Set<Integer> stored = new java.util.HashSet<>();
        for (AbstractInsnNode i : b.instructions) {
            if (i instanceof VarInsnNode v && v.getOpcode() >= Opcodes.ISTORE) stored.add(v.var);
            if (i instanceof IincInsnNode v) stored.add(v.var);
        }
        for (int k = 0; k < count; k++) {
            code.add(places[k]);
            AbstractInsnNode i = now.insns.get(from + k);
            if (isReturn(i)) {
                if (tail) throw new Unfit("returns before a return");
                answer(code, result, slots, true);
                code.add(new JumpInsnNode(Opcodes.GOTO, end));
                continue;
            }
            switch (i.getType()) {
                case AbstractInsnNode.TABLESWITCH_INSN, AbstractInsnNode.LOOKUPSWITCH_INSN, AbstractInsnNode.INVOKE_DYNAMIC_INSN -> throw new Unfit("a switch or a lambda");
                default -> { }
            }
            if (i.getOpcode() == Opcodes.ATHROW || i.getOpcode() == Opcodes.RET) throw new Unfit("throws");
            if (i instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESPECIAL && !m.name.equals("<init>")) throw new Unfit("calls a private or super method");
            if (i instanceof JumpInsnNode j) {
                Integer to = now.labels.get(j.label);
                if (to == null || to < from || to > from + count) throw new Unfit("jumps into the method");
                code.add(new JumpInsnNode(j.getOpcode(), places[to - from]));
                continue;
            }
            AbstractInsnNode copy = i.clone(Map.of());
            if (copy instanceof VarInsnNode v) {
                if (v.var < slots && !(v.var == 0 && !isStatic)) {
                    if (v.getOpcode() >= Opcodes.ISTORE) throw new Unfit("changes a parameter");
                    if (tail && stored.contains(v.var)) throw new Unfit("reads a parameter the method changes");
                }
                if (v.var >= slots) v.var++; // the callback has the first slot after the parameters
                locals = Math.max(locals, v.var + 2);
            } else if (copy instanceof IincInsnNode v) {
                if (v.var < slots) throw new Unfit("changes a parameter");
                v.var++;
            }
            code.add(copy);
        }
        code.add(places[count]);
        if (tail && !isVoid) answer(code, result, slots, false);
        code.add(end);
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(failed);
        code.add(new LdcInsnNode(spec));
        code.add(new InsnNode(Opcodes.SWAP));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLACES, "failed", "(Ljava/lang/String;Ljava/lang/Throwable;)V", false));
        code.add(done);
        code.add(new InsnNode(Opcodes.RETURN));
        h.tryCatchBlocks.add(new TryCatchBlockNode(start, end, failed, "java/lang/Throwable"));
        h.maxLocals = locals + 1;
        h.maxStack = a.maxStack + 6;
        try {
            Frame<BasicValue>[] frames = new Analyzer<>(new BasicVerifier()).analyze(owner, h);
            Frame<BasicValue> last = frames[code.indexOf(end)];
            if (last != null && last.getStackSize() != 0) throw new Unfit("leaves values on the stack");
        } catch (AnalyzerException | RuntimeException e) {
            throw new Unfit("needs values of the method");
        }
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", tail ? "RETURN" : "HEAD"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector.apply(a.name + a.desc))), "at", new ArrayList<>(List.of(at)),
                "cancellable", Boolean.TRUE, "remap", Boolean.FALSE, "require", 0));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        return h;
    }

    /** The value on the stack becomes the method's answer ({@code ends}: also for a method without one, which ends then). */
    private static void answer(InsnList code, Type result, int info, boolean ends) {
        if (result.getSort() == Type.VOID) {
            if (!ends) return;
            code.add(new VarInsnNode(Opcodes.ALOAD, info));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CI, "cancel", "()V", false));
            return;
        }
        String boxed = CoremodConstructorTails.boxed(result);
        if (result.getSort() < Type.ARRAY) code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, boxed, "valueOf", "(" + result.getDescriptor() + ")L" + boxed + ";", false));
        code.add(new VarInsnNode(Opcodes.ALOAD, info));
        code.add(new InsnNode(Opcodes.SWAP));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CIR, "setReturnValue", "(Ljava/lang/Object;)V", false));
    }
}
