package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Another mod that wraps the same call may keep its {@code Operation} and call it later in the target method: a cache of linked shader programs
 * puts off both {@code getOrCreate} calls until the link step. MixinExtras has ended the sugar parameters ({@code @Local}, {@code @Share}) of our
 * wrapper by then ("disposed LocalRef"), and every shader fails to load. So a wrapper on such a call takes what it needs from the target object and keeps its
 * state there too, not per thread.
 */
class DeferredOperationsTest {
    private static final String WRAP = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final String SUGAR = "Lcom/llamalad7/mixinextras/sugar/";

    @Test
    void theShaderProgramWrapperNeedsNothingThatEndsWithTheCall() throws IOException {
        ClassNode mixin = new ClassNode();
        try (InputStream in = getClass().getResourceAsStream("ShaderContainmentMixin.class")) {
            new ClassReader(in).accept(mixin, ClassReader.SKIP_CODE);
        }
        List<MethodNode> wrappers = new ArrayList<>();
        for (MethodNode m : mixin.methods) if (all(m.visibleAnnotations, m.invisibleAnnotations).stream().anyMatch(a -> a.desc.equals(WRAP))) wrappers.add(m);
        assertEquals(1, wrappers.size());
        for (MethodNode m : wrappers) {
            assertFalse(sugar(m.visibleParameterAnnotations) || sugar(m.invisibleParameterAnnotations), m.name + " reads sugar, which has ended when another mod calls the operation late");
            assertEquals(0, m.access & Opcodes.ACC_STATIC, m.name + " is static: it cannot ask its own shader");
        }
        for (FieldNode f : mixin.fields) assertFalse(Type.getType(f.desc).getClassName().equals("java.lang.ThreadLocal"), f.name + ": one shader's failure belongs to that shader, not to the thread");
    }

    private static boolean sugar(List<AnnotationNode>[] parameters) {
        if (parameters == null) return false;
        for (List<AnnotationNode> of : parameters) if (of != null && of.stream().anyMatch(a -> a.desc.startsWith(SUGAR))) return true;
        return false;
    }

    private static List<AnnotationNode> all(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) out.addAll(a);
        if (b != null) out.addAll(b);
        return out;
    }
}
