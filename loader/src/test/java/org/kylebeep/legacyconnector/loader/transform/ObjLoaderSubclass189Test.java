package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's class that extends Forge 1.8.9's OBJLoader, an enum in 1.12.2. */
class ObjLoaderSubclass189Test {
    private static final String LOADER = "legacyconnector/v1_12_2/net/minecraftforge/client/model/obj/OBJLoader";

    private static ClassNode own() {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/FlippedLoader";
        c.superName = LOADER;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, LOADER, "<init>", "()V", false);
        init.visitInsn(RETURN);
        c.methods.add(init);
        return c;
    }

    private static Hierarchy hierarchy() {
        return new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_12_2);
    }

    @Test
    void theSubclassExtendsAPlainLoader() {
        ClassNode c = own();
        assertEquals(1, ObjLoaderSubclass189.apply(c, hierarchy(), LegacyVersion.V1_8_9));
        assertEquals(ObjLoaderSubclass189.BASE, c.superName);
        assertEquals(ObjLoaderSubclass189.BASE, ((MethodInsnNode) c.methods.get(0).instructions.get(1)).owner);
    }

    @Test
    void newerJarsStayAsTheyAre() {
        ClassNode c = own();
        assertEquals(0, ObjLoaderSubclass189.apply(c, hierarchy(), LegacyVersion.V1_9_4));
        assertEquals(LOADER, c.superName);
    }
}
