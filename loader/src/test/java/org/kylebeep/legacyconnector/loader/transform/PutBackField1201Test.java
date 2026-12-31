package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** An accessor of a field 1.21.1 dropped and the layer's mixin puts back stays; one of a field nobody has goes. */
class PutBackField1201Test {
    private static int accessorsLeft(String field) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        c.name = "test/EffectAccessor";
        c.superName = "java/lang/Object";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/effect/MobEffectInstance")))));
        c.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        for (String f : new String[] {"amplifier", field}) {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "test$" + f, f.equals("amplifier") ? "()I" : "()Ljava/util/Optional;", null, null);
            AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
            a.values = new ArrayList<>(List.of("value", f));
            m.visibleAnnotations = new ArrayList<>(List.of(a));
            c.methods.add(m);
        }
        Mixin1201.apply(c, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats());
        return c.methods.size();
    }

    @Test
    void theFactorDataOfAnEffectIsThere() {
        assertEquals(1, accessorsLeft("goneData"));
        assertEquals(2, accessorsLeft("factorData"));
    }
}
