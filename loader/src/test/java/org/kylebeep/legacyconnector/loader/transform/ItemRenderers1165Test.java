package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** {@code new ItemStackTileEntityRenderer()} of 1.13.2 to 1.16.5 gets the model set that fills the renderer's models in its constructor (ItemRenderers1165). */
class ItemRenderers1165Test {
    @Test
    void theOldConstructorFillsTheModels() {
        String renderer = "net/minecraft/client/renderer/BlockEntityWithoutLevelRenderer", m = "org/kylebeep/legacyconnector/v1_16_5/migrate/";
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5")) {
            var made = TagEntries1182Test.run(source, l -> {
                l.add(new TypeInsnNode(Opcodes.NEW, renderer));
                l.add(new InsnNode(Opcodes.DUP));
                l.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, renderer, "<init>", "()V", false));
                l.add(new InsnNode(Opcodes.POP));
            });
            assertEquals(List.of(m + "Render1165.itemRendererDispatcher", m + "ItemRenderers1165.models", renderer + ".<init>"),
                    TagEntries1182Test.calls(made).stream().map(c -> c.owner + "." + c.name).toList(), source);
        }
    }
}
