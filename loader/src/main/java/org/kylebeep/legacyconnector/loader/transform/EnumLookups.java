package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashMap;
import java.util.Map;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Enum lookups by name that the shim's class-backed enums must pass through. A legacy enum that is a class in the layer (none of the shims' since
 * {@code tools/dev/check_former_enums.py} looks for them; its ALLOWED list names the rest) makes {@code Enum.valueOf(Type.class, name)} fail with "is not an enum
 * class", and its result could not even be held as a {@code java.lang.Enum}. Rewritten, keeping the stack shape and every frame:
 * <ul>
 *   <li>{@code Enum.valueOf(Class, String)} whose result is cast straight to another type calls {@code EnumCompat.valueOf}, which returns Object
 *   (the cast that follows types it);</li>
 *   <li>a mod's own generic lookup ({@code <T extends Enum<T>> T getEnum(String, Class<T>)}: a static method returning
 *   {@code Enum} whose every return is such a lookup) gets an Object-returning twin, and the calls of this jar set whose result is cast
 *   straight to another type use it. The original stays for other callers.</li>
 * </ul>
 * And {@code values()} of the mods' own enums shows the constants another mod adds late ({@link org.kylebeep.legacyconnector.loader.shim.EnumValuesField}).
 */
public final class EnumLookups {
    private EnumLookups() {}

    private static final String ENUM = "java/lang/Enum";
    private static final String VALUE_OF_DESC = "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Enum;";
    private static final String HELPER = "org/kylebeep/legacyconnector/compat/jdk/EnumCompat";
    private static final String HELPER_DESC = "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;";
    private static final String TWIN_PREFIX = "mcc$obj$";

    /** Rewrites the lookups of a jar set's classes and opens their enums' arrays; returns how many call sites changed. */
    public static int apply(Map<String, ClassNode> nodes) {
        for (ClassNode node : nodes.values()) org.kylebeep.legacyconnector.loader.shim.EnumValuesField.open(node);
        // the mods' own lookup methods that qualify, by owner.name+desc
        Map<String, MethodNode> lookups = new HashMap<>();
        Map<String, ClassNode> ownerOf = new HashMap<>();
        for (ClassNode node : nodes.values()) {
            if ((node.access & Opcodes.ACC_INTERFACE) != 0) continue;
            for (MethodNode m : node.methods) {
                if (isLookup(m)) {
                    lookups.put(node.name + "." + m.name + m.desc, m);
                    ownerOf.put(node.name + "." + m.name + m.desc, node);
                }
            }
        }
        int changed = 0;
        Map<String, String> twins = new HashMap<>();
        for (ClassNode node : nodes.values()) {
            // a copy: a call to a lookup of the SAME class adds the twin to this list while it is walked (ConcurrentModificationException,
            // which ended the whole translation of a mod set)
            for (MethodNode m : new java.util.ArrayList<>(node.methods)) {
                if (m.instructions == null || m.instructions.size() == 0 || m.name.startsWith(TWIN_PREFIX)) continue;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    if (!castToOtherType(call)) continue;
                    if (call.owner.equals(ENUM) && call.name.equals("valueOf") && call.desc.equals(VALUE_OF_DESC)) {
                        call.owner = HELPER;
                        call.desc = HELPER_DESC;
                        call.itf = false;
                        changed++;
                        continue;
                    }
                    String key = call.owner + "." + call.name + call.desc;
                    MethodNode target = lookups.get(key);
                    if (target == null) continue;
                    String twinDesc = Type.getMethodDescriptor(Type.getType(Object.class), Type.getArgumentTypes(call.desc));
                    String twinName = twins.computeIfAbsent(key, k -> {
                        ClassNode owner = ownerOf.get(k);
                        MethodNode twin = twinOf(target, twinDesc);
                        owner.methods.add(twin);
                        return twin.name;
                    });
                    call.name = twinName;
                    call.desc = twinDesc;
                    changed++;
                }
            }
        }
        return changed;
    }

    /** A static method returning Enum whose every return value comes straight from Enum.valueOf (or is null). */
    private static boolean isLookup(MethodNode m) {
        if (m.instructions == null || m.instructions.size() == 0 || m.name.startsWith("<")) return false;
        if ((m.access & Opcodes.ACC_STATIC) == 0) return false;
        if (!Type.getReturnType(m.desc).getDescriptor().equals("L" + ENUM + ";")) return false;
        boolean any = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode c && c.owner.equals(ENUM) && c.name.equals("valueOf")) {
                AbstractInsnNode next = real(c.getNext());
                if (next == null || next.getOpcode() != Opcodes.ARETURN) return false;
                any = true;
            } else if (insn.getOpcode() == Opcodes.ARETURN) {
                AbstractInsnNode prev = realBack(insn.getPrevious());
                boolean fromLookup = prev instanceof MethodInsnNode c && c.owner.equals(ENUM) && c.name.equals("valueOf");
                if (!fromLookup && (prev == null || prev.getOpcode() != Opcodes.ACONST_NULL)) return false;
            }
        }
        return any;
    }

    private static MethodNode twinOf(MethodNode m, String desc) {
        MethodNode twin = new MethodNode(Opcodes.ASM9, (m.access & ~Opcodes.ACC_PUBLIC & ~Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC,
                TWIN_PREFIX + m.name, desc, null, m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
        m.accept(new org.objectweb.asm.commons.MethodRemapper(twin, new org.objectweb.asm.commons.SimpleRemapper(Map.of())) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                if (opcode == Opcodes.INVOKESTATIC && owner.equals(ENUM) && name.equals("valueOf") && descriptor.equals(VALUE_OF_DESC)) {
                    super.visitMethodInsn(opcode, HELPER, "valueOf", HELPER_DESC, false);
                } else {
                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                }
            }
        });
        twin.name = TWIN_PREFIX + m.name;
        twin.desc = desc;
        twin.signature = null;
        twin.visibleAnnotations = null;
        twin.invisibleAnnotations = null;
        twin.visibleParameterAnnotations = null;
        twin.invisibleParameterAnnotations = null;
        return twin;
    }

    /** The call's result is cast at once to a type other than Enum (the generic lookup's caller). */
    private static boolean castToOtherType(MethodInsnNode call) {
        AbstractInsnNode next = real(call.getNext());
        return next instanceof TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST && !cast.desc.equals(ENUM) && !cast.desc.startsWith("[");
    }

    private static AbstractInsnNode real(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) insn = insn.getNext();
        return insn;
    }

    private static AbstractInsnNode realBack(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) insn = insn.getPrevious();
        return insn;
    }
}
