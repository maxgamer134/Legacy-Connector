package org.kylebeep.legacyconnector.loader.transform;

import java.lang.reflect.InvocationTargetException;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** One call of the game as an old mod's class makes it, after the loader's pass, run against the real classes. */
public final class OneCall1201 implements Opcodes {
    private static int made;

    private OneCall1201() {}

    public static Object virtual(String version, String owner, String name, String desc, Object... args) {
        return run(version, INVOKEVIRTUAL, owner, name, desc, args);
    }

    public static Object ofStatic(String version, String owner, String name, String desc, Object... args) {
        return run(version, INVOKESTATIC, owner, name, desc, args);
    }

    /** A call of Forge's own classes, by the names they have after the loader's renames: the rows of {@code forge-call-rewrites.tsv} apply first. */
    public static Object forge(String version, String owner, String name, String desc, Object... args) {
        return run(version, true, INVOKEVIRTUAL, owner, name, desc, args);
    }

    private static Object run(String version, int opcode, String owner, String name, String desc, Object... args) {
        return run(version, false, opcode, owner, name, desc, args);
    }

    private static Object run(String version, boolean forge, int opcode, String owner, String name, String desc, Object... args) {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/OneCall" + ++made;
        node.superName = "java/lang/Object";
        String all = opcode == INVOKESTATIC ? desc : "(L" + owner + ";" + desc.substring(1);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", all, null, null);
        int slot = 0;
        for (Type t : Type.getArgumentTypes(all)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = m.maxLocals = slot + 2;
        node.methods.add(m);
        if (forge) ForgeApiRewrites1201.apply(node, ForgeApiRewrites1201.table(version));
        Class<?> c = define(version, node);
        try {
            for (var r : c.getDeclaredMethods()) if (r.getName().equals("run")) return r.invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Error x) throw x;
            if (e.getCause() instanceof RuntimeException x) throw x;
            throw new AssertionError(e.getCause());
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("no run");
    }

    /** The class as the pass hands it on, in a loader of its own above the game's. */
    public static Class<?> define(String version, ClassNode node) {
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource(version));
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        node.accept(w);
        byte[] b = w.toByteArray();
        return new ClassLoader(OneCall1201.class.getClassLoader()) {
            Class<?> it() {
                return defineClass(node.name.replace('/', '.'), b, 0, b.length);
            }
        }.it();
    }
}
