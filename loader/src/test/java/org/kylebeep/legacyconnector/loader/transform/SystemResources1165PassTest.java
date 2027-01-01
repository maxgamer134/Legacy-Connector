package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Files asked for through the system class loader get the asking class handed along; a class that never names that loader stays as it is. */
class SystemResources1165PassTest implements Opcodes {
    private static final String LOADER = "java/lang/ClassLoader", STREAM = "(Ljava/lang/String;)Ljava/io/InputStream;";

    private static ClassNode asking(MethodInsnNode from, MethodInsnNode call) {
        ClassNode node = new ClassNode();
        node.version = V1_8;
        node.name = "mod/Loader";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_STATIC, "read", "()Ljava/io/InputStream;", null, null);
        if (from != null) m.instructions.add(from);
        m.instructions.add(new LdcInsnNode("mod/research.json"));
        m.instructions.add(call);
        m.instructions.add(new InsnNode(ARETURN));
        node.methods.add(m);
        return node;
    }

    @Test
    void theAskingClassIsHandedAlong() {
        ClassNode node = asking(new MethodInsnNode(INVOKESTATIC, LOADER, "getSystemClassLoader", "()Ljava/lang/ClassLoader;", false),
                new MethodInsnNode(INVOKEVIRTUAL, LOADER, "getResourceAsStream", STREAM, false));
        assertEquals(1, SystemResources1165Pass.apply(node));
        var code = node.methods.get(0).instructions;
        assertEquals(Type.getObjectType("mod/Loader"), ((LdcInsnNode) code.get(2)).cst);
        MethodInsnNode call = (MethodInsnNode) code.get(3);
        assertEquals("stream(Ljava/lang/ClassLoader;Ljava/lang/String;Ljava/lang/Class;)Ljava/io/InputStream;", call.name + call.desc);
    }

    @Test
    void theStaticQuestionToo() {
        ClassNode node = asking(null, new MethodInsnNode(INVOKESTATIC, LOADER, "getSystemResourceAsStream", STREAM, false));
        assertEquals(1, SystemResources1165Pass.apply(node));
        assertEquals("(Ljava/lang/String;Ljava/lang/Class;)Ljava/io/InputStream;", ((MethodInsnNode) node.methods.get(0).instructions.get(2)).desc);
    }

    @Test
    void anotherLoaderStays() {
        ClassNode node = asking(new MethodInsnNode(INVOKESTATIC, "mod/Loader", "loader", "()Ljava/lang/ClassLoader;", false),
                new MethodInsnNode(INVOKEVIRTUAL, LOADER, "getResourceAsStream", STREAM, false));
        assertEquals(0, SystemResources1165Pass.apply(node));
    }
}
