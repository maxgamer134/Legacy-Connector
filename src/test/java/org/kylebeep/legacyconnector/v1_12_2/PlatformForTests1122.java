package org.kylebeep.legacyconnector.v1_12_2;

import java.io.IOException;
import java.lang.invoke.MethodHandles;
import org.kylebeep.legacyconnector.core.LegacyPlatform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * {@link Platform1122} as it was compiled, under another name and without the listeners its static block hangs into the game: those need a loaded game, which
 * no unit test has, and would stay there for the other tests.
 */
public final class PlatformForTests1122 {
    private PlatformForTests1122() {}

    public static LegacyPlatform make() throws Exception {
        String name = Platform1122.class.getName().replace('.', '/');
        var node = new ClassNode();
        try (var in = Platform1122.class.getResourceAsStream("/" + name + ".class")) {
            if (in == null) throw new IOException(name);
            new ClassReader(in).accept(new ClassRemapper(node, new SimpleRemapper(name, name + "ForTests" + Long.toHexString(System.nanoTime()))), 0);
        }
        int left = 0;
        for (var method : node.methods) {
            if (!method.name.equals("<clinit>")) continue;
            for (var at : method.instructions.toArray()) {
                if (!(at instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.startsWith("org/kylebeep/")
                        || Type.getReturnType(call.desc) != Type.VOID_TYPE) continue;
                for (Type argument : Type.getArgumentTypes(call.desc)) method.instructions.insertBefore(call, new InsnNode(argument.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                method.instructions.remove(call);
                left++;
            }
        }
        if (left == 0) throw new AssertionError("the static block of " + name + " looks different now");
        var writer = new ClassWriter(0);
        node.accept(writer);
        Class<?> type = MethodHandles.lookup().defineClass(writer.toByteArray());
        var declared = type.getDeclaredField("configsDeclared"); // it asks NeoForge for the scanned mods, of which there are none
        declared.setAccessible(true);
        declared.setBoolean(null, true);
        var made = type.getDeclaredConstructor();
        made.setAccessible(true);
        return (LegacyPlatform) made.newInstance();
    }
}
