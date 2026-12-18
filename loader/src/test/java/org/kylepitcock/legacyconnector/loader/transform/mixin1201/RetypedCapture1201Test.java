package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A {@code @ModifyReturnValue} handler that captures the target's parameters, one of which 1.21.1 retyped (EnchantmentHelper.getAvailableEnchantmentResults:
 * {@code (int, ItemStack, boolean)} became {@code (int, ItemStack, Stream)}): a captured parameter the handler never reads is dropped (the handler captures
 * the prefix that still fits); one it reads is left alone.
 */
class RetypedCapture1201Test {
    private static final String HOST = "net/minecraft/world/item/enchantment/EnchantmentHelper";
    private static final String TARGET = "(ILnet/minecraft/world/item/ItemStack;Ljava/util/stream/Stream;)Ljava/util/List;";
    private static final String OLD_HANDLER = "(Ljava/util/List;ILnet/minecraft/world/item/ItemStack;Z)Ljava/util/List;";
    private static final String MODIFY_RETURN = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";

    private static final HostIndex INDEX = new HostIndex() {
        public boolean hasClass(String owner) { return HOST.equals(owner); }
        public Lookup methods(String owner, String name) {
            if (!HOST.equals(owner)) return null;
            return "getAvailableEnchantmentResults".equals(name) ? new Lookup(List.of(TARGET), List.of(TARGET), true) : new Lookup(List.of(), List.of(), true);
        }
        public Boolean isStatic(String owner, String name, String desc) { return HOST.equals(owner) ? Boolean.TRUE : null; }
        public Boolean hasField(String owner, String name) { return null; }
    };

    private static MethodNode handler(boolean readsFlag) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "filter", OLD_HANDLER, null, null);
        AnnotationNode a = new AnnotationNode(MODIFY_RETURN);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("getAvailableEnchantmentResults"))));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        if (readsFlag) {
            m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 3));
            m.instructions.add(new InsnNode(Opcodes.POP));
        }
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxLocals = 4;
        return m;
    }

    private static ClassNode mixin(MethodNode handler) {
        ClassNode node = new ClassNode();
        node.name = "mod/mixin/EnchantmentHelperMixin";
        node.methods.add(handler);
        return node;
    }

    @Test
    void anUnreadRetypedCaptureIsDropped() {
        MethodNode h = handler(false);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(mixin(h), List.of(HOST), INDEX, java.util.Map.of(), counts));
        assertEquals("(Ljava/util/List;ILnet/minecraft/world/item/ItemStack;)Ljava/util/List;", h.desc);
        assertEquals(1, h.visibleAnnotations.size(), "the injection stays");
        assertEquals(1, counts.handlersChanged);
        assertTrue(counts.notes.stream().anyMatch(n -> n.contains("boolean dropped")), counts.notes.toString());
    }

    @Test
    void aReadRetypedCaptureIsLeftAlone() {
        MethodNode h = handler(true);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        InjectionRepair.run(mixin(h), List.of(HOST), INDEX, java.util.Map.of(), counts);
        assertEquals(OLD_HANDLER, h.desc);
        assertEquals(0, counts.handlersChanged);
    }
}
