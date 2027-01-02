package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Biomancy's golems find their target through an invoker of 1.16's {@code ServerWorld.findAddedOrPendingEntity}; only plain calls were renamed. */
class RenamedInvoker1165Test {
    @Test
    void anInvokerFollowsTheRenameRowOfItsMethod() {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        c.name = "test/ServerLevelAccessor";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "mod$find", "(Ljava/util/UUID;)Lnet/minecraft/world/entity/Entity;", null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        a.values = new ArrayList<>(List.of("value", "findAddedOrPendingEntity"));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);
        assertEquals(1, Mixin1201.renamedInvokers(c, List.of("net/minecraft/server/level/ServerLevel"), Mc1201Tables.forSource("1.16.5")).size());
        assertEquals(List.of("value", "getEntity"), a.values);
    }
}
