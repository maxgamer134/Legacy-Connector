package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Performance mods answer these methods at their head (a cached listing, a cap of their own) or without the method the game asks. Mixin
 * finds a method's returns before it adds such an answer, so an injector at RETURN never sees it, and of two at HEAD only the first runs. Here the hook wraps
 * the whole method, or the call.
 */
class EarlyAnswersTest {
    @ParameterizedTest
    @CsvSource({
            "FileToIdConverterUnlistedMixin, wrapmethod/WrapMethod, listMatchingResources",
            "FileToIdConverterUnlistedMixin, wrapmethod/WrapMethod, listMatchingResourceStacks",
            "MobCategoryCapMixin, wrapmethod/WrapMethod, getMaxInstancesPerChunk",
            "LevelTickingBlocks1165Mixin, wrapoperation/WrapOperation, tickBlockEntities",
            "ServerLevelScheduledTicks1165Mixin, wrapoperation/WrapOperation, runBlockEvents"})
    void theHookSeesAnAnswerGivenEarly(String mixin, String injector, String method) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream in = getClass().getResourceAsStream(mixin + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
        }
        List<String> hooks = new ArrayList<>();
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> annotations : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (annotations == null) continue;
                for (AnnotationNode a : annotations) {
                    if (a.values == null) continue;
                    int at = a.values.indexOf("method");
                    if (at >= 0) hooks.add(a.desc + " " + a.values.get(at + 1));
                }
            }
        }
        assertTrue(hooks.contains("Lcom/llamalad7/mixinextras/injector/" + injector + "; [" + method + "]"), () -> mixin + " hooks " + hooks);
    }
}
