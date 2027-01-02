package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 1.18.2's {@code MutableComponent} was an interface, and a mod's interface mixin on it ({@code @Mixin(MutableComponent.class) interface ... extends
 * ComponentKJS}) added default methods. 1.19 made it a class, and Mixin rejects an interface mixin on a class: the mixin becomes an abstract class.
 */
class MixinOnUninterfaced1182Test {
    private static final String MUTABLE = "net/minecraft/network/chat/MutableComponent";
    private static final String MIXIN = "mod/mixin/MutableComponentMixin";

    private static ClassNode mixin(String target) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE;
        node.name = MIXIN;
        node.superName = "java/lang/Object";
        node.interfaces = new ArrayList<>(List.of("mod/core/ComponentKJS"));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", List.of(Type.getObjectType(target))));
        node.invisibleAnnotations = new ArrayList<>(List.of(a));
        MethodNode shadow = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getStyle", "()Lnet/minecraft/network/chat/Style;", null, null);
        MethodNode self = new MethodNode(Opcodes.ACC_PUBLIC, "self", "()L" + MUTABLE + ";", null, null);
        self.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        self.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, MIXIN, "getStyle", "()Lnet/minecraft/network/chat/Style;", true));
        self.instructions.add(new InsnNode(Opcodes.POP));
        self.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        self.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(shadow);
        node.methods.add(self);
        return node;
    }

    @Test
    void anInterfaceMixinOnAClassNowBecomesAnAbstractClass() {
        ClassNode node = mixin(MUTABLE);
        assertEquals(1, StageInterfaces.mixinOnClass(node, Set.of(MUTABLE)));
        assertEquals(0, node.access & Opcodes.ACC_INTERFACE);
        assertTrue((node.access & Opcodes.ACC_ABSTRACT) != 0);
        assertEquals(List.of("mod/core/ComponentKJS"), node.interfaces);
        MethodInsnNode call = (MethodInsnNode) node.methods.get(1).instructions.get(1);
        assertEquals(Opcodes.INVOKEVIRTUAL, call.getOpcode());
        assertFalse(call.itf);
        assertTrue((node.methods.get(0).access & Opcodes.ACC_ABSTRACT) != 0, "the shadow stays abstract");
    }

    /** Repurposed Structures' accessor of SimpleReloadableResourceManager, made an abstract class, ended in IncompatibleClassChangeError at its caller. */
    @Test
    void anAccessorInterfaceStaysAnInterface() {
        ClassNode node = mixin(MUTABLE);
        node.methods.remove(1);
        MethodNode accessor = node.methods.get(0);
        accessor.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;")));
        assertEquals(0, StageInterfaces.mixinOnClass(node, Set.of(MUTABLE)));
        assertTrue((node.access & Opcodes.ACC_INTERFACE) != 0);
    }

    @Test
    void aMixinOnAnInterfaceThatStayedOneIsLeftAlone() {
        ClassNode node = mixin("net/minecraft/network/chat/Component");
        assertEquals(0, StageInterfaces.mixinOnClass(node, Set.of(MUTABLE)));
        assertTrue((node.access & Opcodes.ACC_INTERFACE) != 0);
    }
}
