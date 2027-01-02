package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A bridge calls the mod's old method, so a dedicated server must lose it together with an {@code @OnlyIn(CLIENT)} old method. */
class BridgeSide1201Test implements Opcodes {
    private static final String ONLY_IN = "Lnet/neoforged/api/distmarker/OnlyIn;";
    private static final String OLD = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V";
    private static final String NEW =
            "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/Item$TooltipContext;Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V";

    private static boolean[] marks(boolean clientOnly) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Wand";
        n.superName = "net/minecraft/world/item/Item";
        MethodNode m = new MethodNode(ACC_PUBLIC, "appendHoverText", OLD, null, null);
        m.instructions.add(new InsnNode(RETURN));
        if (clientOnly) {
            AnnotationNode a = new AnnotationNode(ONLY_IN);
            a.values = new ArrayList<>(List.of("value", new String[] {"Lnet/neoforged/api/distmarker/Dist;", "CLIENT"}));
            m.visibleAnnotations = new ArrayList<>(List.of(a));
        }
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        MethodNode bridge = n.methods.stream().filter(x -> x.desc.equals(NEW)).findFirst().orElseThrow();
        return new boolean[] {marked(m), marked(bridge)};
    }

    private static boolean marked(MethodNode m) {
        return m.visibleAnnotations != null && m.visibleAnnotations.stream().anyMatch(a -> a.desc.equals(ONLY_IN));
    }

    @Test
    void theBridgeIsOnTheSideOfTheMethodItCalls() {
        boolean[] client = marks(true), both = marks(false);
        assertEquals(List.of(true, true), List.of(client[0], client[1]));
        assertEquals(List.of(false, false), List.of(both[0], both[1]));
    }
}
