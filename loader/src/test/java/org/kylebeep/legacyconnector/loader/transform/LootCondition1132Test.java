package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

/** 1.13's loot condition {@code testCondition(random, context)}, written by a mod as a class and as a lambda: the game asks {@code test(context)}. */
class LootCondition1132Test {
    private static final String CONDITION = "net/minecraft/world/level/storage/loot/predicates/LootItemCondition";
    private static final String OLD = "(Ljava/util/Random;Lnet/minecraft/world/level/storage/loot/LootContext;)Z";

    @Test
    void aClassAnswersTheGame() {
        ClassNode n = node();
        n.interfaces.add(CONDITION);
        n.methods.add(always(Opcodes.ACC_PUBLIC, "func_186618_a"));
        apply(n);
        MethodNode test = n.methods.stream().filter(m -> m.name.equals("test") && m.desc.equals("(Ljava/lang/Object;)Z")).findFirst().orElse(null);
        assertNotNull(test, "the game's test reaches the mod's condition");
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : test.instructions) if (in instanceof MethodInsnNode c) calls.add(c.name);
        assertEquals(List.of("random", "context", "func_186618_a"), calls);
    }

    @Test
    void aLambdaAnswersTheGame() {
        ClassNode n = node();
        n.methods.add(always(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "lambda$0"));
        MethodNode make = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "()L" + CONDITION + ";", null, null);
        InvokeDynamicInsnNode lambda = new InvokeDynamicInsnNode("func_186618_a", "()L" + CONDITION + ";",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                                + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                Type.getMethodType(OLD), new Handle(Opcodes.H_INVOKESTATIC, "test/Condition", "lambda$0", OLD, false), Type.getMethodType(OLD));
        make.instructions.add(lambda);
        make.instructions.add(new InsnNode(Opcodes.ARETURN));
        make.maxStack = 1;
        n.methods.add(make);
        apply(n);
        assertEquals("func_186618_a", lambda.name);
        assertEquals(OLD, ((Type) lambda.bsmArgs[0]).getDescriptor());
        assertEquals("()Lorg/kylebeep/legacyconnector/v1_13_2/migrate/OldLootCondition1132;", lambda.desc, "the layer's interface hands the random and the context on");
    }

    private static MethodNode always(int access, String name) {
        MethodNode m = new MethodNode(access, name, OLD, null, null);
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 1;
        m.maxLocals = 3;
        return m;
    }

    private static ClassNode node() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "test/Condition";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        return n;
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.13.2"));
    }
}
