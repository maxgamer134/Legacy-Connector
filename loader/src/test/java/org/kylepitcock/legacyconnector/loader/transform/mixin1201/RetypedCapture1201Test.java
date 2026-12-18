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

    private static final String PLAYER = "net/minecraft/world/level/saveddata/maps/MapItemSavedData$HoldingPlayer";
    private static final String MAP_ID = "Lnet/minecraft/world/level/saveddata/maps/MapId;";
    private static final String PACKET = "Lnet/minecraft/network/protocol/Packet;";
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
    private static final String HOLDER = "Lnet/minecraft/core/Holder;";
    private static final String ATTRIBUTE = "Lnet/minecraft/world/entity/ai/attributes/Attribute;";

    private static HostIndex single(String host, String method, String desc) {
        return new HostIndex() {
            public boolean hasClass(String owner) { return host.equals(owner); }
            public Lookup methods(String owner, String name) {
                if (!host.equals(owner)) return null;
                return method.equals(name) ? new Lookup(List.of(desc), List.of(desc), true) : new Lookup(List.of(), List.of(), true);
            }
            public Boolean isStatic(String owner, String name, String d) { return host.equals(owner) ? Boolean.FALSE : null; }
            public Boolean hasField(String owner, String name) { return null; }
        };
    }

    private static MethodNode reader(String method, String desc, int loadOpcode, int slot) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "modify", desc, null, null);
        AnnotationNode a = new AnnotationNode(MODIFY_RETURN);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method))));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        m.instructions.add(new VarInsnNode(loadOpcode, slot));
        m.instructions.add(new InsnNode(loadOpcode == Opcodes.ILOAD ? Opcodes.POP : Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxLocals = slot + 1;
        m.maxStack = 1;
        return m;
    }

    @Test
    void aReadMapIdCaptureIsConvertedBackToTheIntId() {
        // 1.20.1: nextUpdatePacket(int mapId); 1.21.1: nextUpdatePacket(MapId)
        MethodNode h = reader("nextUpdatePacket", "(" + PACKET + "I)" + PACKET, Opcodes.ILOAD, 2);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(mixin(h), List.of(PLAYER), single(PLAYER, "nextUpdatePacket", "(" + MAP_ID + ")" + PACKET), java.util.Map.of(), counts));
        assertEquals("(" + PACKET + MAP_ID + ")" + PACKET, h.desc);
        var first = h.instructions.getFirst();
        assertEquals(Opcodes.ALOAD, first.getOpcode());
        assertEquals("id", ((org.objectweb.asm.tree.MethodInsnNode) first.getNext()).name);
        assertEquals(Opcodes.ISTORE, first.getNext().getNext().getOpcode());
        assertTrue(counts.notes.stream().anyMatch(n -> n.contains("converted back")), counts.notes.toString());
    }

    @Test
    void aReadHolderCaptureIsConvertedBackToItsValue() {
        // 1.20.1: getAttributeValue(Attribute); 1.21.1: getAttributeValue(Holder<Attribute>)
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "modify", "(D" + ATTRIBUTE + ")D", null, null);
        AnnotationNode a = new AnnotationNode(MODIFY_RETURN);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("getAttributeValue"))));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        h.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        h.instructions.add(new InsnNode(Opcodes.POP));
        h.instructions.add(new VarInsnNode(Opcodes.DLOAD, 1));
        h.instructions.add(new InsnNode(Opcodes.DRETURN));
        h.maxLocals = 4;
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(mixin(h), List.of(LIVING), single(LIVING, "getAttributeValue", "(" + HOLDER + ")D"), java.util.Map.of(), counts));
        assertEquals("(D" + HOLDER + ")D", h.desc);
        var first = h.instructions.getFirst();
        assertEquals(3, ((VarInsnNode) first).var, "the slot after the double");
        assertEquals("value", ((org.objectweb.asm.tree.MethodInsnNode) first.getNext()).name);
        assertEquals(Opcodes.CHECKCAST, first.getNext().getNext().getOpcode());
        assertEquals(Opcodes.ASTORE, first.getNext().getNext().getNext().getOpcode());
    }
}
