package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** porting_lib's redirect in ClipContext's constructor: 1.21.1 makes the call before this(), where Mixin takes a static handler only. */
class ConstructorPreSuperTest {
    private static final String CLIP = "net/minecraft/world/level/ClipContext";
    private static final String OF = "Lnet/minecraft/world/phys/shapes/CollisionContext;of(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/shapes/CollisionContext;";

    private static AnnotationNode annotation(String desc, Object... values) {
        AnnotationNode a = new AnnotationNode(desc);
        a.values = new ArrayList<>(List.of(values));
        return a;
    }

    private static MethodNode redirect(ClassNode node, String method, String target, int var) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "redirect", "(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/shapes/CollisionContext;", null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(annotation("Lorg/spongepowered/asm/mixin/injection/Redirect;", "method", List.of(method),
                "at", annotation("Lorg/spongepowered/asm/mixin/injection/At;", "value", "INVOKE", "target", target))));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, var));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(m);
        return m;
    }

    private static ClassNode mixin() {
        ClassNode node = new ClassNode();
        node.name = "mod/ClipMixin";
        return node;
    }

    @Test
    void aHandlerThatDoesNotUseThisIsMadeStatic() {
        ClassNode node = mixin();
        MethodNode m = redirect(node, "<init>", OF, 1);
        assertEquals(1, ConstructorPreSuper.apply(node, List.of(CLIP), new ArrayList<>()));
        assertTrue((m.access & Opcodes.ACC_STATIC) != 0);
        assertEquals(0, ((VarInsnNode) m.instructions.get(0)).var);
        assertEquals(1, m.visibleAnnotations.size());
    }

    @Test
    void aHandlerThatUsesThisIsLeftOut() {
        ClassNode node = mixin();
        MethodNode m = redirect(node, "<init>", OF, 0);
        assertEquals(1, ConstructorPreSuper.apply(node, List.of(CLIP), new ArrayList<>()));
        assertTrue(m.visibleAnnotations.isEmpty());
        assertEquals(0, m.access & Opcodes.ACC_STATIC);
    }

    @Test
    void otherPlacesStay() {
        ClassNode node = mixin();
        // not a constructor, another call, and the constructor that does not have the call
        MethodNode plain = redirect(node, "clip", OF, 1);
        MethodNode other = redirect(node, "<init>", "Lnet/minecraft/world/phys/shapes/CollisionContext;empty()Lnet/minecraft/world/phys/shapes/CollisionContext;", 1);
        MethodNode delegate = redirect(node, "<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/ClipContext$Block;"
                + "Lnet/minecraft/world/level/ClipContext$Fluid;Lnet/minecraft/world/phys/shapes/CollisionContext;)V", OF, 1);
        assertEquals(0, ConstructorPreSuper.apply(node, List.of(CLIP), new ArrayList<>()));
        for (MethodNode m : List.of(plain, other, delegate)) assertEquals(0, m.access & Opcodes.ACC_STATIC);
    }
}
