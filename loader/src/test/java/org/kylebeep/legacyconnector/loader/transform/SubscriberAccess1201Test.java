package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Forge's EventAccessTransformer: non-private @SubscribeEvent methods and their class become public; private ones and other methods stay. */
class SubscriberAccess1201Test implements Opcodes {
    private static MethodNode method(int access, String name, boolean subscribe) {
        MethodNode m = new MethodNode(access, name, "(Ljava/lang/Object;)V", null, null);
        if (subscribe) m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lnet/neoforged/bus/api/SubscribeEvent;")));
        return m;
    }

    @Test
    void packagePrivateAndProtectedHandlersBecomePublicWithTheirClass() {
        ClassNode n = new ClassNode();
        n.access = ACC_FINAL; // package-private class
        n.name = "mod/Main";
        MethodNode setup = method(ACC_STATIC, "commonSetup", true);
        MethodNode prot = method(ACC_PROTECTED, "onTick", true);
        MethodNode priv = method(ACC_PRIVATE | ACC_STATIC, "hidden", true);
        MethodNode plain = method(ACC_STATIC, "helper", false);
        n.methods.addAll(List.of(setup, prot, priv, plain));

        assertEquals(2, SubscriberAccess1201.apply(n, false));
        assertEquals(ACC_PUBLIC | ACC_STATIC, setup.access);
        assertEquals(ACC_PUBLIC, prot.access);
        assertEquals(ACC_PRIVATE | ACC_STATIC, priv.access, "private handlers stay private, as on Forge");
        assertEquals(ACC_STATIC, plain.access);
        assertTrue((n.access & ACC_PUBLIC) != 0);
        assertTrue((n.access & ACC_FINAL) != 0);
    }

    @Test
    void aNeoForgeJarsPrivateStaticHandlerIsRegisteredToo() {
        ClassNode n = new ClassNode();
        n.access = ACC_PUBLIC;
        n.name = "mod/ClientModEvents";
        MethodNode screens = method(ACC_PRIVATE | ACC_STATIC, "registerScreens", true);
        MethodNode instance = method(ACC_PRIVATE, "own", true);
        n.methods.addAll(List.of(screens, instance));
        assertEquals(1, SubscriberAccess1201.apply(n, true));
        assertEquals(ACC_PUBLIC | ACC_STATIC, screens.access);
        assertEquals(ACC_PRIVATE, instance.access);
    }

    @Test
    void aClassWithoutHandlersIsLeftAlone() {
        ClassNode n = new ClassNode();
        n.access = 0;
        n.name = "mod/Util";
        n.methods.add(method(ACC_STATIC, "helper", false));
        assertEquals(0, SubscriberAccess1201.apply(n, false));
        assertEquals(0, n.access);
    }
}
