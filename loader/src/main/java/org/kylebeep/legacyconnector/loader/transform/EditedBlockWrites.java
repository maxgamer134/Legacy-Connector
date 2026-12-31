package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A hook a jar mod wrote into {@code setBlock(x, y, z, id)} and {@code setBlockAndMetadata(x, y, z, id, meta)} of its own copy of the game's {@code World}: a static method
 * of the jar finds who takes the write ({@code (World, x, y, z, id)}, an object of a type that is not the game's), that object is asked for the number to write and
 * told after the write (the {@code SAPI.BlockSet} of ShockAhPI, which Aether 1.0's portal needs). The layer drops the copy; the three calls are read from it and
 * become a {@code BlockWriteHooks.Hook}. Works on the jar's original names, before any renaming.
 */
final class EditedBlockWrites {
    static final String HOLDER = "EditedBlockWrites_";
    static final String RUNTIME = "org/kylebeep/legacyconnector/v1_6_4/bridge/BlockWriteHooks";

    private EditedBlockWrites() {}

    /** The three calls of one method; {@code after} may be missing. */
    private record Calls(MethodInsnNode find, MethodInsnNode replace, MethodInsnNode after) {
        String key() {
            return name(find) + name(replace) + (after == null ? "" : name(after));
        }

        private static String name(MethodInsnNode m) {
            return m.owner + "." + m.name + m.desc;
        }
    }

    static List<String> apply(Map<String, byte[]> classes, Predicate<String> game) {
        for (var e : List.copyOf(classes.entrySet())) {
            if (!game.test(e.getKey())) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                continue; // unreadable: reported by the translation
            }
            List<Calls> found = new ArrayList<>();
            TreeSet<String> left = new TreeSet<>();
            for (MethodNode m : node.methods) {
                if ((m.access & Opcodes.ACC_STATIC) != 0 || !m.desc.equals("(IIII)Z") && !m.desc.equals("(IIIII)Z")) continue;
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKESTATIC || game.test(c.owner) || !c.desc.startsWith("(L" + node.name + ";IIII)")) continue;
                    Calls calls = calls(node.name, c);
                    if (calls != null) found.add(calls);
                    else left.add(c.owner + "." + c.name);
                }
            }
            List<String> notes = new ArrayList<>();
            List<String> mods = EditedDimensions.mods(classes);
            // both methods ask the same three; anything else is no such hook
            boolean one = !found.isEmpty() && found.stream().map(Calls::key).distinct().count() == 1 && !mods.isEmpty();
            if (one) {
                String name = HOLDER + mods.get(0).replace('/', '_');
                classes.put(name, holder(name, node.name, found.get(0)));
                EditedDimensions.enter(classes, mods, name);
                notes.add("Took over the block hook this jar wrote into Minecraft's own World: " + found.get(0).find.owner + "." + found.get(0).find.name);
            } else {
                for (Calls c : found) left.add(c.find.owner + "." + c.find.name);
            }
            if (!left.isEmpty()) notes.add("Block hooks in a modified Minecraft class of this jar that could not be taken over: " + String.join(", ", left));
            if (!notes.isEmpty()) return notes; // there is one World
        }
        return List.of();
    }

    private static Calls calls(String world, MethodInsnNode find) {
        String type = find.desc.substring(find.desc.indexOf(')') + 1);
        if (!type.startsWith("L")) return null;
        String owner = type.substring(1, type.length() - 1);
        MethodInsnNode replace = null, after = null;
        for (AbstractInsnNode i = find.getNext(); i != null; i = i.getNext()) {
            if (!(i instanceof MethodInsnNode c) || !c.owner.equals(owner) || c.getOpcode() == Opcodes.INVOKESTATIC) continue;
            if (replace == null && c.desc.equals("(L" + world + ";IIII)I")) replace = c;
            else if (replace != null && after == null && c.desc.equals("(L" + world + ";IIII)V")) after = c;
            else return null; // it asks more than that
        }
        return replace == null ? null : new Calls(find, replace, after);
    }

    private static byte[] holder(String name, String world, Calls calls) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null, "java/lang/Object", new String[] {RUNTIME + "$Hook"});
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        end(m, Opcodes.RETURN);
        m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, EditedDimensions.ENTER, "()V", null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, name);
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "<init>", "()V", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "register", "(L" + RUNTIME + "$Hook;)V", false);
        end(m, Opcodes.RETURN);
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "find", "(L" + world + ";IIII)Ljava/lang/Object;", null, null);
        m.visitCode();
        write(m, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, calls.find.owner, calls.find.name, calls.find.desc, calls.find.itf);
        end(m, Opcodes.ARETURN);
        told(w, "replace", world, calls.replace, "I", Opcodes.IRETURN);
        told(w, "after", world, calls.after, "V", Opcodes.RETURN);
        w.visitEnd();
        return w.toByteArray();
    }

    private static void told(ClassWriter w, String method, String world, MethodInsnNode call, String result, int back) {
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, method, "(Ljava/lang/Object;L" + world + ";IIII)" + result, null, null);
        m.visitCode();
        if (call != null) {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitTypeInsn(Opcodes.CHECKCAST, call.owner);
            write(m, 2);
            m.visitMethodInsn(call.getOpcode(), call.owner, call.name, call.desc, call.itf);
        }
        end(m, back);
    }

    /** The world, the place and the number, from the variable {@code first} on. */
    private static void write(MethodVisitor m, int first) {
        m.visitVarInsn(Opcodes.ALOAD, first);
        for (int i = 1; i <= 4; i++) m.visitVarInsn(Opcodes.ILOAD, first + i);
    }

    private static void end(MethodVisitor m, int back) {
        m.visitInsn(back);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
