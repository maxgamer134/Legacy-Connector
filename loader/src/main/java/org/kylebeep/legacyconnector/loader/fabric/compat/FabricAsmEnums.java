package org.kylebeep.legacyconnector.loader.fabric.compat;

import org.objectweb.asm.tree.AnnotationNode;
import java.util.Set;
import java.util.Map;
import java.util.List;
import java.util.HashSet;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fabric-ASM, the library mods nest to add constants to the game's enums. A mod names the constructor of 1.20.1, and the library writes calls of it into the enum's
 * static initializer without looking: an enum whose constructor 1.21.1 changed ({@code Pose}) fails to load, and the game with it. The library's enum step asks the
 * layer first ({@code EnumExtensions.fit}), which adds a constructor of the old shape, or says that the constants stay away.
 */
public final class FabricAsmEnums {
    static final String EXTENDER = "com/chocohead/mm/EnumExtender", ADDER = "com/chocohead/mm/api/EnumAdder", TINKERERS = "com/chocohead/mm/api/ClassTinkerers";
    private static final Set<String> CATEGORIES = Set.of("net/minecraft/class_1886", "net/minecraft/world/item/enchantment/EnchantmentCategory");
    private static final String GONE = "org/kylebeep/legacyconnector/fabric/v1_20_1/GoneEnums";
    private static final String GUARD = "org/kylebeep/legacyconnector/fabric/v1_20_1/GuardedTransforms";
    private static final String NODE = "org/objectweb/asm/tree/ClassNode", HELPER = "org/kylebeep/legacyconnector/fabric/v1_20_1/EnumExtensions";

    private FabricAsmEnums() {}

    /**
     * A constant added to an enum with its own subclass names, as superclass, the mixin class the mod puts on that enum: Fabric-ASM makes the enum the
     * superclass when it adds the constant. For an enum that is gone nothing does, and a mixin class cannot be loaded, so such a subclass of a mixin of the
     * enchantment category stands on its own: the layer only asks it for its own method.
     */
    public static void detach(Map<String, byte[]> originals, Map<String, byte[]> entries) {
        Set<String> mixins = new HashSet<>();
        for (var e : originals.entrySet()) if (e.getKey().endsWith(".class") && ofCategory(e.getValue())) mixins.add(e.getKey().substring(0, e.getKey().length() - 6));
        if (mixins.isEmpty()) return;
        for (var e : entries.entrySet()) {
            if (!e.getKey().endsWith(".class")) continue;
            String parent = new ClassReader(e.getValue()).getSuperName();
            if (!mixins.contains(parent) || mixins.contains(e.getKey().substring(0, e.getKey().length() - 6))) continue;
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, 0);
            node.superName = "java/lang/Object";
            for (MethodNode m : node.methods) for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(parent) && call.name.equals("<init>")) call.owner = node.superName;
            }
            e.setValue(write(node));
        }
    }

    /** Whether the mod adds enum constants through Fabric-ASM. */
    public static boolean addsConstants(Map<String, byte[]> entries) {
        return entries.entrySet().stream().anyMatch(e -> e.getKey().endsWith(".class") && !e.getKey().startsWith("com/chocohead/")
                && new String(e.getValue(), StandardCharsets.ISO_8859_1).contains(ADDER));
    }

    private static boolean ofCategory(byte[] data) {
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(node, ClassReader.SKIP_CODE);
        for (var annotations : Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (annotations == null) continue;
            for (AnnotationNode a : annotations) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
                for (int i = 1; i < a.values.size(); i += 2) {
                    if (a.values.get(i) instanceof List<?> list && list.stream().anyMatch(o -> CATEGORIES.contains(
                            (o instanceof Type t ? t.getInternalName() : String.valueOf(o)).replace('.', '/')))) return true;
                }
            }
        }
        return false;
    }

    public static byte[] fit(String entry, byte[] data) {
        if (entry.equals(ADDER + ".class")) return gone(data);
        if (!entry.equals(EXTENDER + ".class")) return lookups(data);
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            Type[] args = Type.getArgumentTypes(m.desc);
            if ((m.access & Opcodes.ACC_STATIC) == 0 || !m.desc.endsWith(")V") || m.instructions.size() == 0) continue;
            int adder = -1, target = -1;
            for (int i = 0, slot = 0; i < args.length; slot += args[i++].getSize()) {
                if (args[i].getSort() != Type.OBJECT) continue;
                if (args[i].getInternalName().equals(ADDER)) adder = slot;
                if (args[i].getInternalName().equals(NODE)) target = slot;
            }
            if (adder < 0 || target < 0) continue;
            LabelNode go = new LabelNode();
            InsnList ask = new InsnList();
            ask.add(new VarInsnNode(Opcodes.ALOAD, target));
            ask.add(new VarInsnNode(Opcodes.ALOAD, adder));
            ask.add(new FieldInsnNode(Opcodes.GETFIELD, ADDER, "parameterTypes", "[Lorg/objectweb/asm/Type;"));
            ask.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "fit", "(L" + NODE + ";[Lorg/objectweb/asm/Type;)Z", false));
            ask.add(new JumpInsnNode(Opcodes.IFNE, go));
            ask.add(new InsnNode(Opcodes.RETURN));
            ask.add(go);
            ask.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            // two frames may not share a place
            ask.add(new InsnNode(Opcodes.NOP));
            m.instructions.insert(ask);
            m.maxStack = Math.max(m.maxStack, 2);
            changed = true;
        }
        if (!changed) return data;
        return write(node);
    }

    /** {@code EnumAdder.build()} registers nothing for an enum that is gone: {@code GoneEnums} keeps the constants for the stand-in. */
    private static byte[] gone(byte[] data) {
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (!m.name.equals("build") || !m.desc.equals("()V")) continue;
            LabelNode go = new LabelNode();
            InsnList ask = new InsnList();
            ask.add(new VarInsnNode(Opcodes.ALOAD, 0));
            ask.add(new FieldInsnNode(Opcodes.GETFIELD, ADDER, "type", "Ljava/lang/String;"));
            ask.add(new VarInsnNode(Opcodes.ALOAD, 0));
            ask.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ADDER, "getAdditions", "()Ljava/util/Collection;", false));
            ask.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GONE, "take", "(Ljava/lang/String;Ljava/util/Collection;)Z", false));
            ask.add(new JumpInsnNode(Opcodes.IFEQ, go));
            ask.add(new InsnNode(Opcodes.RETURN));
            ask.add(go);
            ask.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            ask.add(new InsnNode(Opcodes.NOP));
            m.instructions.insert(ask);
            m.maxStack = Math.max(m.maxStack, 2);
            return write(node);
        }
        return data;
    }

    /**
     * {@code ClassTinkerers.getEnum(type, "NAME")}: the type may be the stand-in of an enum 1.21.1 no longer has, which is no enum, so Fabric-ASM's own loop
     * fails on it. Every lookup asks the layer, which looks at the class it is given. A class transformation a mod hands to the library goes through
     * {@code GuardedTransforms}, which undoes one that no longer fits.
     */
    private static byte[] lookups(byte[] data) {
        if (!new String(data, StandardCharsets.ISO_8859_1).contains(TINKERERS)) return data;
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals(TINKERERS)) continue;
                if ((call.name.equals("addTransformation") || call.name.equals("addReplacement")) && call.desc.equals("(Ljava/lang/String;Ljava/util/function/Consumer;)V")) {
                    m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "guard", "(Ljava/util/function/Consumer;)Ljava/util/function/Consumer;", false));
                    changed = true;
                    continue;
                }
                if (!call.name.equals("getEnum")) continue;
                AbstractInsnNode next = in.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (next == null || next.getOpcode() != Opcodes.CHECKCAST) m.instructions.insert(call, new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Enum"));
                call.owner = GONE;
                call.name = "lookup";
                call.desc = "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;";
                changed = true;
            }
        }
        return changed ? write(node) : data;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter w = new ClassWriter(0);
        node.accept(w);
        return w.toByteArray();
    }
}
