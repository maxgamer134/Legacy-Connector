package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mixin's own method whose name and descriptor NeoForge 1.21.1 gave its target as a method of the other kind (static against instance: {@code
 * StructureTemplate.processEntityInfos}, which porting_lib adds as an instance method): merging it would replace the game's method, and every caller of
 * that one fails with an {@code IncompatibleClassChangeError}. The mixin's method is renamed, with its calls in the mixin.
 */
public final class StaticClash {
    private StaticClash() {}

    private static final String SUFFIX = "$legacyconnector";

    /** {@code isStatic(target, name+desc)}: the game's method, or null when the target has none. Returns the number of methods renamed. */
    public static int apply(ClassNode node, List<String> targets, BiFunction<String, String, Boolean> isStatic, List<String> notes) {
        Map<String, String> renamed = new HashMap<>();
        for (MethodNode m : node.methods) {
            if (m.name.startsWith("<") || (m.access & Opcodes.ACC_SYNTHETIC) != 0 || mixinMember(m)) continue;
            boolean own = (m.access & Opcodes.ACC_STATIC) != 0;
            for (String target : targets) {
                Boolean game = isStatic.apply(target, m.name + m.desc);
                if (game == null || game == own) continue;
                renamed.put(m.name + m.desc, m.name + SUFFIX);
                notes.add("Mixin " + node.name + ": its method " + m.name + " is renamed, 1.21.1's " + target + " has a " + (game ? "static" : "instance")
                        + " method of that signature (an interface the mixin adds no longer reaches it)");
                break;
            }
        }
        if (renamed.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            String to = renamed.get(m.name + m.desc);
            if (to != null) m.name = to;
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode call && call.owner.equals(node.name)) {
                    call.name = renamed.getOrDefault(call.name + call.desc, call.name);
                } else if (i instanceof InvokeDynamicInsnNode dynamic) {
                    for (int a = 0; a < dynamic.bsmArgs.length; a++) {
                        if (dynamic.bsmArgs[a] instanceof Handle h && h.getOwner().equals(node.name) && renamed.containsKey(h.getName() + h.getDesc())) {
                            dynamic.bsmArgs[a] = new Handle(h.getTag(), h.getOwner(), renamed.get(h.getName() + h.getDesc()), h.getDesc(), h.isInterface());
                        }
                    }
                }
            }
        }
        return renamed.size();
    }

    /**
     * A {@code @Shadow} method the game made an instance method (it was static) or static (it was an instance method): mixin refuses the class. The
     * shadow follows the game and so do the mixin's calls, where the receiver is known: {@code this} in an instance method of the mixin, and for one that
     * became static the receiver is dropped. A shadow a static method of the mixin calls stays as it was. Returns the number of shadows changed.
     */
    public static int shadows(ClassNode node, List<String> targets, BiFunction<String, String, Boolean> isStatic, List<String> notes) {
        int n = 0;
        for (MethodNode shadow : node.methods) {
            if (!annotated(shadow, "Lorg/spongepowered/asm/mixin/Shadow;")) continue;
            boolean own = (shadow.access & Opcodes.ACC_STATIC) != 0;
            Boolean game = null;
            for (String target : targets) {
                if (game == null) game = isStatic.apply(target, shadow.name + shadow.desc);
            }
            if (game == null || game == own) continue;
            if (own && node.methods.stream().anyMatch(m -> (m.access & Opcodes.ACC_STATIC) != 0 && m != shadow && !calls(m, node, shadow).isEmpty())) continue;
            for (MethodNode m : node.methods) {
                for (MethodInsnNode call : calls(m, node, shadow)) retarget(m, call, game);
            }
            shadow.access ^= Opcodes.ACC_STATIC;
            if ((shadow.access & Opcodes.ACC_ABSTRACT) != 0) {
                // a static method cannot be abstract; the body never runs, mixin takes the game's method
                shadow.access &= ~Opcodes.ACC_ABSTRACT;
                shadow.instructions.clear();
                shadow.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
                shadow.instructions.add(new InsnNode(Opcodes.ATHROW));
                shadow.maxStack = 1;
            }
            shadow.maxLocals = Math.max(shadow.maxLocals, Type.getArgumentsAndReturnSizes(shadow.desc) >> 2);
            notes.add("Mixin " + node.name + ": its shadow " + shadow.name + " is " + (game ? "static" : "an instance method") + " as in 1.21.1");
            n++;
        }
        return n;
    }

    private static List<MethodInsnNode> calls(MethodNode in, ClassNode mixin, MethodNode shadow) {
        List<MethodInsnNode> found = new ArrayList<>();
        for (AbstractInsnNode i : in.instructions) {
            if (i instanceof MethodInsnNode call && call.owner.equals(mixin.name) && call.name.equals(shadow.name) && call.desc.equals(shadow.desc)) found.add(call);
        }
        return found;
    }

    /** The arguments go to new locals while the receiver is taken from under them, or put there. */
    private static void retarget(MethodNode m, MethodInsnNode call, boolean toStatic) {
        Type[] args = Type.getArgumentTypes(call.desc);
        int[] slots = new int[args.length];
        for (int a = 0; a < args.length; a++) {
            slots[a] = m.maxLocals;
            m.maxLocals += args[a].getSize();
        }
        InsnList before = new InsnList();
        for (int a = args.length - 1; a >= 0; a--) before.add(new VarInsnNode(args[a].getOpcode(Opcodes.ISTORE), slots[a]));
        before.add(toStatic ? new InsnNode(Opcodes.POP) : new VarInsnNode(Opcodes.ALOAD, 0));
        for (int a = 0; a < args.length; a++) before.add(new VarInsnNode(args[a].getOpcode(Opcodes.ILOAD), slots[a]));
        m.instructions.insertBefore(call, before);
        call.setOpcode(toStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL);
        m.maxStack++;
    }

    private static boolean annotated(MethodNode m, String desc) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list != null && list.stream().anyMatch(a -> a.desc.equals(desc))) return true;
        }
        return false;
    }

    /** Shadows, overwrites, injectors, accessors and what is marked unique have rules of their own. */
    private static boolean mixinMember(MethodNode m) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (a.desc.startsWith("Lorg/spongepowered/") || a.desc.startsWith("Lcom/llamalad7/")) return true;
            }
        }
        return false;
    }
}
