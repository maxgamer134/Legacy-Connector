package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class ClientHandCoremodHookMixinTest {
    private static ClassNode read(String name) throws Exception {
        try (var in = ClientHandCoremodHookMixinTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            var node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static MethodNode method(ClassNode owner, String name) {
        return owner.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private static Object value(AnnotationNode annotation, String key) {
        for (int i = 0; i < annotation.values.size(); i += 2) if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        return null;
    }

    /**
     * The game draws what the hands put into the buffer as the last thing of renderHandsWithItems. A hook that runs after it (a mod's weapon in the other hand) leaves its
     * drawing for the next one, which happens with the matrices of the screen: it was not to be seen.
     */
    @Test
    void theEndOfTheHandsIsBeforeTheyAreDrawn() throws Exception {
        var hook = method(read("org/kylebeep/legacyconnector/mixin/ClientHandCoremodHookMixin"), "legacyconnector$coremodHandItemsEnd");
        var inject = hook.visibleAnnotations.stream().filter(a -> a.desc.endsWith("/Inject;")).findFirst().orElseThrow();
        var at = (AnnotationNode) ((java.util.List<?>) value(inject, "at")).get(0);
        var game = method(read("net/minecraft/client/renderer/ItemInHandRenderer"), "renderHandsWithItems");
        var calls = Arrays.stream(game.instructions.toArray()).filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast)
                .map(c -> "L" + c.owner + ";" + c.name + c.desc).toList();
        assertEquals("INVOKE", value(at, "value"));
        assertEquals(calls.get(calls.size() - 1), value(at, "target"));
        assertEquals(1, java.util.Collections.frequency(calls, value(at, "target")));
    }
}
