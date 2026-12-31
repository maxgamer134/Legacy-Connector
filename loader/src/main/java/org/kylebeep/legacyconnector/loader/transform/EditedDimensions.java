package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A dimension a jar mod wrote into its own copy of the game's {@code WorldProvider}: {@code getProviderForDimension(int)} got a line
 * {@code if (id == 7) return new WorldProviderMod()}, as there was nothing to register one with. The layer drops such copies, so the dimension did not exist. The line is
 * read from the copy before it is dropped, and the dimension is registered on the server when ModLoader makes the mod ({@code PortalDimensions}). A copy that also makes a
 * teleporter of the mod where the game makes its own (the server's journey between dimensions) gives the dimension that teleporter.
 * Works on the jar's original names, before any renaming.
 */
public final class EditedDimensions {
    /** The generated class with the entries (default package, like the classes of these jars). */
    public static final String HOLDER = "EditedDimensions_";
    static final String ENTER = "enter";

    private EditedDimensions() {}

    /** {@code teleporter} is true for the game's class of that name. Adds the entries' class to {@code classes} and calls it where the jar's mods are made; the edited copies stay for the caller to drop. Returns report notes. */
    public static List<String> apply(Map<String, byte[]> classes, Predicate<String> game, Predicate<String> teleporter) {
        TreeMap<Integer, String> providers = new TreeMap<>();
        TreeSet<String> left = new TreeSet<>();
        List<ClassNode> copies = new ArrayList<>();
        for (var e : classes.entrySet()) {
            if (!game.test(e.getKey())) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                continue; // unreadable: reported by the translation
            }
            copies.add(node);
            for (MethodNode m : node.methods) {
                if ((m.access & Opcodes.ACC_STATIC) == 0 || !m.desc.equals("(I)L" + node.name + ";")) continue;
                for (AbstractInsnNode i : m.instructions) {
                    // a provider the mod's own code gives: which dimension it is for is not in this line
                    if (i instanceof MethodInsnNode c && !c.name.equals("<init>") && classes.containsKey(c.owner) && !game.test(c.owner)
                            && Type.getReturnType(c.desc).getSort() == Type.OBJECT) left.add(c.owner + "." + c.name);
                    if (!(i instanceof TypeInsnNode made) || i.getOpcode() != Opcodes.NEW || !classes.containsKey(made.desc) || game.test(made.desc)) continue;
                    Integer id = idOf(made);
                    if (id == null || id >= -1 && id <= 1 || providers.putIfAbsent(id, made.desc) != null) left.add(made.desc);
                }
            }
        }
        List<String> notes = new ArrayList<>();
        if (!providers.isEmpty()) {
            List<String> mods = mods(classes);
            if (mods.isEmpty()) {
                left.addAll(providers.values());
            } else {
                String name = HOLDER + mods.get(0).replace('/', '_'); // two jars of the same version do not share it
                enter(classes, mods, name);
                classes.put(name, holder(name, providers, teleporters(copies, classes, game, teleporter, providers.keySet())));
                notes.add("Registered the dimension(s) this jar wrote into Minecraft's own table: " + providers);
            }
        }
        if (!left.isEmpty()) notes.add("World providers a modified Minecraft class of this jar makes that could not be taken over: " + String.join(", ", left));
        return notes;
    }

    /** The number of {@code if (id == number) return new Provider();} for the provider made at {@code made}; null for any other code. */
    private static Integer idOf(TypeInsnNode made) {
        AbstractInsnNode jump = code(made.getPrevious(), false), number = jump == null ? null : code(jump.getPrevious(), false);
        AbstractInsnNode id = number == null ? null : code(number.getPrevious(), false);
        AbstractInsnNode dup = code(made.getNext(), true), init = dup == null ? null : code(dup.getNext(), true), back = init == null ? null : code(init.getNext(), true);
        if (!(jump instanceof JumpInsnNode) || jump.getOpcode() != Opcodes.IF_ICMPNE || !(id instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ILOAD || v.var != 0
                || dup.getOpcode() != Opcodes.DUP || !(init instanceof MethodInsnNode c) || !c.name.equals("<init>") || !c.owner.equals(made.desc) || !c.desc.equals("()V")
                || back == null || back.getOpcode() != Opcodes.ARETURN) return null;
        return number(number);
    }

    private static Integer number(AbstractInsnNode i) {
        if (i instanceof IntInsnNode n && n.getOpcode() != Opcodes.NEWARRAY) return n.operand;
        if (i instanceof LdcInsnNode l) return l.cst instanceof Integer n ? n : null;
        return i instanceof InsnNode && i.getOpcode() >= Opcodes.ICONST_M1 && i.getOpcode() <= Opcodes.ICONST_5 ? i.getOpcode() - Opcodes.ICONST_0 : null;
    }

    /**
     * Per dimension the jar's teleporter: made in a method of a copy that names the number and also makes the game's own. Where such a method makes several of the
     * jar's, each goes with the numbers named since the one before it.
     */
    private static Map<Integer, String> teleporters(List<ClassNode> copies, Map<String, byte[]> classes, Predicate<String> game, Predicate<String> teleporter, Collection<Integer> ids) {
        Map<Integer, String> out = new LinkedHashMap<>();
        for (ClassNode copy : copies) {
            for (MethodNode m : copy.methods) {
                boolean games = false;
                TreeSet<String> made = new TreeSet<>();
                TreeSet<Integer> numbers = new TreeSet<>(), since = new TreeSet<>();
                Map<Integer, String> each = new LinkedHashMap<>();
                for (AbstractInsnNode i : m.instructions) {
                    Integer n = number(i);
                    if (n != null && ids.contains(n)) {
                        numbers.add(n);
                        since.add(n);
                    }
                    if (i.getOpcode() != Opcodes.NEW) continue;
                    String t = ((TypeInsnNode) i).desc;
                    if (teleporter.test(t)) games = true;
                    else if (classes.containsKey(t) && !game.test(t) && teleporter.test(new ClassReader(classes.get(t)).getSuperName())) {
                        made.add(t);
                        for (int id : since) each.putIfAbsent(id, t);
                        since.clear();
                    }
                }
                if (!games) continue;
                if (made.size() == 1) for (int id : numbers) out.putIfAbsent(id, made.first());
                else each.forEach(out::putIfAbsent);
            }
        }
        return out;
    }

    /** The jar's own ModLoader mods: every one enters the dimensions, whichever is loaded first. */
    static List<String> mods(Map<String, byte[]> classes) {
        TreeSet<String> out = new TreeSet<>();
        for (var e : classes.entrySet()) {
            try {
                String of = new ClassReader(e.getValue()).getSuperName();
                if ("BaseMod".equals(of) || "BaseModMp".equals(of) || "forge/NetworkMod".equals(of)) out.add(e.getKey());
            } catch (RuntimeException ex) {
                // unreadable: reported by the translation
            }
        }
        return new ArrayList<>(out);
    }

    /** Calls {@code holder.enter()} at the end of every constructor of the mods. */
    static void enter(Map<String, byte[]> classes, List<String> mods, String holder) {
        for (String mod : mods) classes.put(mod, entering(classes.get(mod), holder));
    }

    private static byte[] entering(byte[] mod, String holder) {
        ClassReader r = new ClassReader(mod);
        ClassWriter w = new ClassWriter(0);
        r.accept(new ClassVisitor(Opcodes.ASM9, w) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                return !name.equals("<init>") ? mv : new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) super.visitMethodInsn(Opcodes.INVOKESTATIC, holder, ENTER, "()V", false);
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return w.toByteArray();
    }

    private static byte[] holder(String name, Map<Integer, String> providers, Map<Integer, String> teleporters) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, ENTER, "()V", null, null);
        m.visitCode();
        for (var p : providers.entrySet()) {
            m.visitLdcInsn(p.getKey());
            m.visitLdcInsn(Type.getObjectType(p.getValue()));
            String teleporter = teleporters.get(p.getKey());
            if (teleporter == null) m.visitInsn(Opcodes.ACONST_NULL);
            else m.visitLdcInsn(Type.getObjectType(teleporter));
            m.visitMethodInsn(Opcodes.INVOKESTATIC, DimensionTables.RUNTIME, "register", "(ILjava/lang/Class;Ljava/lang/Class;)V", false);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** The nearest real instruction from {@code i} on, in the given direction. */
    private static AbstractInsnNode code(AbstractInsnNode i, boolean forward) {
        while (i != null && i.getOpcode() < 0) i = forward ? i.getNext() : i.getPrevious();
        return i;
    }
}
