package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge up to 1.19.2 asked a used item's {@code onUsingTick} beside the game's {@code onUseTick}. A bridge from one to the other was left out for a class
 * with both, and hid the inherited {@code onUseTick} of a class with one.
 */
class UsingTick1192Test {
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;", LEVEL = "Lnet/minecraft/world/level/Level;", LIVING = "Lnet/minecraft/world/entity/LivingEntity;";
    private static final String USING = "(" + STACK + LIVING + "I)V", USE = "(" + LEVEL + LIVING + STACK + "I)V";
    private static final String USED = "org/kylebeep/legacyconnector/v1_19_2/migrate/UsingTick1192";

    private static ClassNode item(String name, String parent, String... methods) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = name;
        n.superName = parent;
        for (String m : methods) {
            MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, m.substring(0, m.indexOf('(')), m.substring(m.indexOf('(')), null, null);
            method.instructions.add(new InsnNode(Opcodes.RETURN));
            n.methods.add(method);
        }
        return n;
    }

    private static void migrate(String source, ClassNode... nodes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) h.add(n);
        for (ClassNode n : nodes) Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
    }

    private static List<String> names(ClassNode n) {
        return n.methods.stream().map(m -> m.name).toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2"})
    void aUsedItemTicksBesideItsUseTick(String source) {
        ClassNode both = item("test/Both", "net/minecraft/world/item/Item", "onUsingTick" + USING, "onUseTick" + USE);
        ClassNode crossbow = item("test/Bow", "net/minecraft/world/item/CrossbowItem", "onUsingTick" + USING);
        migrate(source, both, crossbow);
        assertTrue(both.interfaces.contains(USED), source + " " + both.interfaces);
        assertTrue(crossbow.interfaces.contains(USED), source + " " + crossbow.interfaces);
        assertEquals(List.of("onUsingTick", "onUseTick"), names(both));
        assertEquals(List.of("onUsingTick"), names(crossbow), "the crossbow's own onUseTick stays");
    }

    @Test
    void forge1201HadNoUsingTick() {
        ClassNode n = item("test/Wand", "net/minecraft/world/item/Item", "onUsingTick" + USING);
        migrate("1.20.1", n);
        assertFalse(n.interfaces.contains(USED));
        assertEquals(List.of("onUsingTick"), names(n));
    }
}
