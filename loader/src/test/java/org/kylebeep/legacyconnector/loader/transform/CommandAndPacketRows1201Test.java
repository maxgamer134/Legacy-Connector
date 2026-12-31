package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code ItemPredicateArgument.getItemPredicate} answers a {@code Result} in 1.21.1 (a call or method reference with the 1.20.1 {@code Predicate} descriptor
 * links to it), and a subclass's own {@code this.write(buf)} on the explosion packet goes through the registry-aware buffer like its super call.
 */
class CommandAndPacketRows1201Test implements Opcodes {
    private static final String ARG = "net/minecraft/commands/arguments/item/ItemPredicateArgument";
    private static final String OLD = "(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)Ljava/util/function/Predicate;";
    private static final String NEW = "(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)L" + ARG + "$Result;";
    private static final String PACKET = "net/minecraft/network/protocol/game/ClientboundExplodePacket";

    private static ClassNode cls(String name, String sup) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = name;
        c.superName = sup;
        return c;
    }

    private static List<AbstractInsnNode> apply(ClassNode c, MethodNode m) {
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) out.add(in);
        return out;
    }

    /** A mod's {@code super.spawnAfterBreak(..)} tells the layer that the game's experience is wanted; the call itself stays. */
    @Test
    void theExperienceAskedOfTheGamesBlockIsNoted() {
        String desc = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V";
        MethodNode m = new MethodNode(ACC_PUBLIC, "spawnAfterBreak", desc, null, null);
        for (int i = 0; i < 5; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new VarInsnNode(org.objectweb.asm.Opcodes.ILOAD, 5));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/world/level/block/DropExperienceBlock", "spawnAfterBreak", desc, false));
        m.instructions.add(new InsnNode(org.objectweb.asm.Opcodes.RETURN));
        m.maxStack = 6;
        m.maxLocals = 6;
        List<String> calls = apply(cls("test/Ore", "net/minecraft/world/level/block/DropExperienceBlock"), m).stream()
                .filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).name).toList();
        assertEquals(List.of("above", "spawnAfterBreak"), calls);
    }

    @Test
    void aDirectCallLinksToTheResultForm() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "pred", "(Lcom/mojang/brigadier/context/CommandContext;)Ljava/util/function/Predicate;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("item"));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, ARG, "getItemPredicate", OLD, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        MethodInsnNode call = apply(cls("test/Commands", "java/lang/Object"), m).stream()
                .filter(i -> i instanceof MethodInsnNode c && c.name.equals("getItemPredicate")).map(i -> (MethodInsnNode) i).findFirst().orElseThrow();
        assertEquals(ARG, call.owner);
        assertEquals(NEW, call.desc);
    }

    @Test
    void theItemArgumentsOfAModsCommandReadADataTag() {
        String context = "Lnet/minecraft/commands/CommandBuildContext;";
        for (String[] kind : new String[][] {{"net/minecraft/commands/arguments/item/ItemArgument", "item"}, {ARG, "itemPredicate"}}) {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "argument", "(" + context + ")V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, kind[0], kind[1], "(" + context + ")L" + kind[0] + ";", false));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, kind[0]));
            m.instructions.add(new InsnNode(DUP));
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, kind[0], "<init>", "(" + context + ")V", false));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new InsnNode(RETURN));
            m.maxStack = 3;
            m.maxLocals = 1;
            List<String> calls = apply(cls("test/Commands", "java/lang/Object"), m).stream().filter(i -> i instanceof MethodInsnNode)
                    .map(i -> ((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name + ((MethodInsnNode) i).desc).toList();
            String made = "org/kylebeep/legacyconnector/v1_20_1/migrate/OldItemArguments1201." + kind[1] + "(" + context + ")L" + kind[0] + ";";
            assertEquals(List.of(made, made), calls);
        }
    }

    @Test
    void aMethodReferenceNoLongerNamesTheOldDescriptor() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "ref", "()Ljava/lang/Object;", null, null);
        Handle bsm = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Type erased = Type.getMethodType("(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)Ljava/lang/Object;");
        m.instructions.add(new InvokeDynamicInsnNode("apply", "()Ljava/util/function/BiFunction;", bsm,
                erased, new Handle(H_INVOKESTATIC, ARG, "getItemPredicate", OLD, false), erased));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 0;
        ClassNode c = cls("test/Wrappers", "java/lang/Object");
        InvokeDynamicInsnNode d = (InvokeDynamicInsnNode) apply(c, m).stream().filter(i -> i instanceof InvokeDynamicInsnNode).findFirst().orElseThrow();
        Handle target = (Handle) d.bsmArgs[1];
        assertTrue(!(target.getOwner().equals(ARG) && target.getDesc().equals(OLD)), "the handle no longer names the removed descriptor: " + target);
    }

    @Test
    void aSubclassCallingItsOwnWriteGetsTheRegistryBuffer() {
        MethodNode m = new MethodNode(ACC_PUBLIC, "writeToBuffer", "(Lnet/minecraft/network/FriendlyByteBuf;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/FireballPacket", "write", "(Lnet/minecraft/network/FriendlyByteBuf;)V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        List<AbstractInsnNode> out = apply(cls("test/FireballPacket", PACKET), m);
        assertTrue(out.stream().anyMatch(i -> i instanceof MethodInsnNode c && c.name.equals("registryBuf")), "the buffer is made registry-aware");
        assertTrue(out.stream().anyMatch(i -> i instanceof MethodInsnNode c && c.name.equals("write")
                && c.desc.equals("(Lnet/minecraft/network/RegistryFriendlyByteBuf;)V")), "the 1.21.1 write is called");
    }
}
