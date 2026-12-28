package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AtlasStitch1201;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The layer's {@code TextureAtlas.prepareToStitch}: hooks capture the set of sprite names at the profiler's first {@code popPush}. */
class AtlasStitch1201Test {
    @Test
    void theSetOfNamesIsTheFirstLocalAtTheFirstSection() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = AtlasStitch1201.class.getResourceAsStream("AtlasStitch1201.class")) {
            new ClassReader(in).accept(node, 0);
        }
        List<MethodNode> methods = node.methods.stream().filter(m -> m.name.equals("prepareToStitch")).toList();
        assertEquals(1, methods.size());
        MethodNode m = methods.get(0);
        assertTrue(m.desc.startsWith("(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/stream/Stream;Lnet/minecraft/util/profiling/ProfilerFiller;I)"), m.desc);
        int at = -1;
        for (AbstractInsnNode i : m.instructions) {
            if (at < 0 && i instanceof MethodInsnNode c && c.owner.equals("net/minecraft/util/profiling/ProfilerFiller") && c.name.equals("popPush")) at = m.instructions.indexOf(i);
        }
        assertTrue(at > 0, "the point mods hook");
        LocalVariableNode set = m.localVariables.stream().filter(v -> v.index == 5).findFirst().orElseThrow();
        assertEquals("Ljava/util/Set;", set.desc);
        assertTrue(m.instructions.indexOf(set.start) < at && m.instructions.indexOf(set.end) > at, "the set is in scope there");
    }

    @Test
    void nothingIsAddedWhenNoModHooksIt() {
        assertEquals(Set.of(), AtlasStitch1201.added(null, Set.of(Identifier.withDefaultNamespace("block/stone")), null));
    }
}
