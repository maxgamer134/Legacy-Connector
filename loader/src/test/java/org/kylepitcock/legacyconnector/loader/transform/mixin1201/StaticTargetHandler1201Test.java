package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An injection into a method 1.21.1 made static: a handler that never reads the mixin instance becomes static, one that does is dropped. */
class StaticTargetHandler1201Test {
    private static final String HOST = "net/minecraft/world/level/block/TripWireHookBlock";
    private static final String DESC = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;ZZILnet/minecraft/world/level/block/state/BlockState;)V";
    private static final String WRAP = "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;";

    private static final HostIndex INDEX = new HostIndex() {
        public boolean hasClass(String owner) { return HOST.equals(owner); }
        public Lookup methods(String owner, String name) {
            return HOST.equals(owner) && "calculateState".equals(name) ? new Lookup(List.of(DESC), List.of(DESC), true) : HOST.equals(owner) ? new Lookup(List.of(), List.of(), true) : null;
        }
        public Boolean isStatic(String owner, String name, String desc) { return HOST.equals(owner) && "calculateState".equals(name) && DESC.equals(desc) ? Boolean.TRUE : null; }
        public Boolean hasField(String owner, String name) { return null; }
    };

    private static MethodNode handler(boolean readsThis) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "fixTripWireDupe", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z", null, null);
        AnnotationNode a = new AnnotationNode(WRAP);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("calculateState"))));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        if (readsThis) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        if (readsThis) m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 4));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.localVariables = new ArrayList<>(List.of(new LocalVariableNode("this", "LMixin;", null, null, null, 0), new LocalVariableNode("level", "Lnet/minecraft/world/level/Level;", null, null, null, 1)));
        m.maxLocals = 5;
        return m;
    }

    private static ClassNode mixin(MethodNode handler) {
        ClassNode node = new ClassNode();
        node.name = "mod/mixin/TripWireHookBlockMixin";
        node.methods.add(handler);
        return node;
    }

    @Test
    void aHandlerThatNeverReadsThisBecomesStatic() {
        MethodNode h = handler(false);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(mixin(h), List.of(HOST), INDEX, java.util.Map.of(), counts));
        assertTrue((h.access & Opcodes.ACC_STATIC) != 0);
        assertEquals(0, ((VarInsnNode) h.instructions.get(0)).var, "level moved from slot 1 to slot 0");
        assertEquals(3, ((VarInsnNode) h.instructions.get(2)).var);
        assertEquals(4, h.maxLocals);
        assertEquals(1, h.localVariables.size());
        assertEquals(0, h.localVariables.get(0).index);
        assertEquals(1, counts.handlersChanged, "frames are recomputed");
        assertEquals(1, h.visibleAnnotations.size(), "the injection stays");
    }

    @Test
    void aHandlerThatReadsThisLosesThatInjection() {
        MethodNode h = handler(true);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        ClassNode node = mixin(h);
        InjectionRepair.run(node, List.of(HOST), INDEX, java.util.Map.of(), counts);
        assertFalse(node.methods.contains(h) && (h.access & Opcodes.ACC_STATIC) != 0, "never made static");
        assertTrue(h.visibleAnnotations == null || h.visibleAnnotations.isEmpty(), "the injection is dropped");
        assertEquals(1, counts.dropped);
        assertTrue(counts.notes.stream().anyMatch(n -> n.contains("reads the mixin instance")), counts.notes.toString());
    }
}
