package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Only a class that names Forge's old {@code modjar} addresses gets the old answers. */
class ModJarUrls1165PassTest {
    /** {@code static void m(URL url, URI uri)}: asks both and opens an address of its own. */
    private static MethodNode method(ClassNode n, String constant) {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "m", "(Ljava/net/URL;Ljava/net/URI;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/net/URL", "getProtocol", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/net/URL", "getHost", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/net/URI", "getScheme", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/net/URL"));
        m.instructions.add(new LdcInsnNode(constant));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/net/URL", "<init>", "(Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        return m;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        }
        return out;
    }

    private static ClassNode node() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.name = "test/Files";
        n.superName = "java/lang/Object";
        return n;
    }

    @Test
    void aClassThatNamesModjarGetsTheOldAnswers() {
        ClassNode n = node();
        MethodNode m = method(n, "modjar://somemod/a.json");
        assertEquals(4, ModJarUrls1165Pass.apply(n));
        assertEquals(List.of("ModJarUrls.protocol(Ljava/net/URL;)Ljava/lang/String;", "ModJarUrls.host(Ljava/net/URL;)Ljava/lang/String;",
                "ModJarUrls.scheme(Ljava/net/URI;)Ljava/lang/String;", "ModJarUrls.address(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/String;",
                "URL.<init>(Ljava/lang/String;)V"), calls(m));
    }

    @Test
    void anyOtherClassKeepsTodaysAnswers() {
        ClassNode n = node();
        List<String> before = calls(method(n, "https://example.org/a"));
        assertEquals(0, ModJarUrls1165Pass.apply(n));
        assertEquals(before, calls(n.methods.get(0)));
    }
}
