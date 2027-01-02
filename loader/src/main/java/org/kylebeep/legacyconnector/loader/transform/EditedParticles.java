package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The particle names a jar mod wrote into its own copy of the game's {@code RenderGlobal}: {@code doSpawnParticle(name, x, y, z, vx, vy, vz)} got lines
 * {@code if (name.equals("myfog")) particle = new EntityMyFogFX(world, x, y, z, vx, vy, vz, 4.5F)}, as there was nothing to register a particle with. The layer drops such
 * copies, so the name made nothing. The lines are read from the copy before it is dropped into a class of the jar which makes the particle, registered by name when the
 * mod is made. A line is taken over when the constructor gets the world, the method's own six numbers and constants. Works on the jar's original names.
 */
public final class EditedParticles {
    /** The generated class (default package, like the classes of these jars). */
    public static final String HOLDER = "EditedParticles_";
    static final String RUNTIME = "org/kylebeep/legacyconnector/v1_6_4/bridge/EditedParticles";
    private static final String DOES = "(Ljava/lang/String;DDDDDD)";

    private EditedParticles() {}

    /** One name: {@code type} is made with {@code ctor}; {@code arguments} are a {@link Number6}, the world, or a constant. */
    private record Made(String type, String ctor, List<Object> arguments) {}

    /** One of the method's own six numbers, 0 to 5. */
    private record Number6(int number) {}

    private static final Object WORLD = new Object();

    static List<String> apply(Map<String, byte[]> classes, Predicate<String> game) {
        Map<String, Made> made = new LinkedHashMap<>();
        TreeSet<String> left = new TreeSet<>();
        for (var e : classes.entrySet()) {
            if (!game.test(e.getKey())) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                continue; // unreadable: reported by the translation
            }
            for (MethodNode m : node.methods) {
                if ((m.access & Opcodes.ACC_STATIC) != 0 || !m.desc.startsWith(DOES + "L")) continue;
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof LdcInsnNode name && name.cst instanceof String text)) continue;
                    // "name".equals(parameter) is written either way round
                    AbstractInsnNode a = next(i), b = a == null ? null : next(a);
                    AbstractInsnNode call = a instanceof VarInsnNode v && v.var == 1 ? b : a;
                    if (!(call instanceof MethodInsnNode c && c.owner.equals("java/lang/String") && c.name.equals("equals"))) continue;
                    AbstractInsnNode jump = next(call), type = jump == null ? null : next(jump);
                    if (jump == null || jump.getOpcode() != Opcodes.IFEQ || !(type instanceof TypeInsnNode t) || t.getOpcode() != Opcodes.NEW) continue;
                    if (!classes.containsKey(t.desc) || game.test(t.desc)) continue;
                    Made particle = read(t, game);
                    if (particle == null) left.add(text);
                    else made.putIfAbsent(text, particle);
                }
            }
        }
        List<String> notes = new ArrayList<>();
        List<String> mods = mods(classes);
        if (!made.isEmpty() && !mods.isEmpty()) {
            String name = HOLDER + mods.get(0).replace('/', '_'); // two jars do not share it
            classes.put(name, holder(name, made));
            EditedDimensions.enter(classes, mods, name);
            notes.add("Took over the particle(s) this jar wrote into Minecraft's own RenderGlobal: " + String.join(", ", made.keySet()));
        } else {
            left.addAll(made.keySet());
        }
        if (!left.isEmpty()) notes.add("Particles a modified Minecraft class of this jar makes that could not be taken over: " + String.join(", ", left));
        return notes;
    }

    private static Made read(TypeInsnNode type, Predicate<String> game) {
        AbstractInsnNode i = next(type);
        if (i == null || i.getOpcode() != Opcodes.DUP) return null;
        List<Object> arguments = new ArrayList<>();
        List<String> types = new ArrayList<>();
        for (i = next(i); i != null; i = next(i)) {
            if (i instanceof MethodInsnNode c && c.name.equals("<init>") && c.owner.equals(type.desc)) {
                Type[] wanted = Type.getArgumentTypes(c.desc);
                if (wanted.length != arguments.size()) return null;
                for (int k = 0; k < wanted.length; k++) {
                    String is = types.get(k), want = wanted[k].getDescriptor();
                    // the renderer holds the client's world, the constructor takes any world
                    boolean world = arguments.get(k) == WORLD && wanted[k].getSort() == Type.OBJECT && game.test(wanted[k].getInternalName());
                    if (!(world || is.equals(want) || is.equals("I") && "ZBSC".contains(want))) return null;
                }
                return new Made(type.desc, c.desc, arguments);
            }
            if (i instanceof VarInsnNode v && v.getOpcode() == Opcodes.DLOAD && v.var >= 2 && v.var <= 12 && v.var % 2 == 0) {
                arguments.add(new Number6((v.var - 2) / 2));
                types.add("D");
            } else if (i instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == 0) {
                i = next(i); // the renderer's world
                if (!(i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.startsWith("L") && game.test(Type.getType(f.desc).getInternalName()))) return null;
                arguments.add(WORLD);
                types.add(f.desc);
            } else if (i instanceof LdcInsnNode l) {
                arguments.add(l.cst);
                types.add(l.cst instanceof Float ? "F" : l.cst instanceof Double ? "D" : l.cst instanceof Integer ? "I" : l.cst instanceof String ? "Ljava/lang/String;" : "?");
            } else if (i instanceof IntInsnNode n && n.getOpcode() != Opcodes.NEWARRAY) {
                arguments.add(n.operand);
                types.add("I");
            } else if (i instanceof InsnNode && i.getOpcode() >= Opcodes.ICONST_M1 && i.getOpcode() <= Opcodes.ICONST_5) {
                arguments.add(i.getOpcode() - Opcodes.ICONST_0);
                types.add("I");
            } else if (i instanceof InsnNode && i.getOpcode() >= Opcodes.FCONST_0 && i.getOpcode() <= Opcodes.FCONST_2) {
                arguments.add((float) (i.getOpcode() - Opcodes.FCONST_0));
                types.add("F");
            } else if (i instanceof InsnNode && (i.getOpcode() == Opcodes.DCONST_0 || i.getOpcode() == Opcodes.DCONST_1)) {
                arguments.add((double) (i.getOpcode() - Opcodes.DCONST_0));
                types.add("D");
            } else {
                return null;
            }
        }
        return null;
    }

    private static AbstractInsnNode next(AbstractInsnNode i) {
        i = i.getNext();
        while (i != null && i.getOpcode() < 0) i = i.getNext();
        return i;
    }

    /** The jar's mods: ModLoader's and those FML finds by their annotation. */
    private static List<String> mods(Map<String, byte[]> classes) {
        TreeSet<String> out = new TreeSet<>(EditedDimensions.mods(classes));
        for (var e : classes.entrySet()) {
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_CODE);
            } catch (RuntimeException ex) {
                continue;
            }
            if (node.visibleAnnotations == null) continue;
            for (AnnotationNode a : node.visibleAnnotations) {
                if (a.desc.equals("Lcpw/mods/fml/common/Mod;")) out.add(e.getKey());
            }
        }
        return new ArrayList<>(out);
    }

    /**
     * {@code enter()} registers the holder with its names; {@code make<i>} is one name's particle, and carries the world's type of the jar, which the renaming turns into
     * the layer's.
     */
    private static byte[] holder(String name, Map<String, Made> made) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor enter = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, EditedDimensions.ENTER, "()V", null, null);
        enter.visitCode();
        int number = 0;
        for (var e : made.entrySet()) {
            Made particle = e.getValue();
            String world = null;
            Type[] wanted = Type.getArgumentTypes(particle.ctor());
            for (int k = 0; k < wanted.length; k++) {
                if (particle.arguments().get(k) == WORLD) world = wanted[k].getDescriptor();
            }
            String method = "make" + number++;
            enter.visitLdcInsn(e.getKey());
            enter.visitLdcInsn(Type.getObjectType(name));
            enter.visitLdcInsn(method);
            enter.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "register", "(Ljava/lang/String;Ljava/lang/Class;Ljava/lang/String;)V", false);
            // (world, x, y, z, vx, vy, vz)
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, method, "(" + (world == null ? "Ljava/lang/Object;" : world) + "DDDDDD)Ljava/lang/Object;", null, null);
            m.visitCode();
            m.visitTypeInsn(Opcodes.NEW, particle.type());
            m.visitInsn(Opcodes.DUP);
            for (Object argument : particle.arguments()) {
                if (argument == WORLD) m.visitVarInsn(Opcodes.ALOAD, 0);
                else if (argument instanceof Number6 p) m.visitVarInsn(Opcodes.DLOAD, 1 + 2 * p.number());
                else m.visitLdcInsn(argument);
            }
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, particle.type(), "<init>", particle.ctor(), false);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        enter.visitInsn(Opcodes.RETURN);
        enter.visitMaxs(0, 0);
        enter.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }
}
