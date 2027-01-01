package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.15's block questions, which 1.16 moved into the block's properties: how a mod block's super calls of them are translated. */
class BlockQuestions1152SuperTest implements Opcodes {
    /** A super call of a 1.15 block question from any method gets Block's body, never the helper that looks for the block's override. */
    @Test
    void superCallsOfBlockQuestionsGetBlocksBody() {
        String block = "net/minecraft/world/level/block/Block", state = "Lnet/minecraft/world/level/block/state/BlockState;";
        String at = "(" + state + "Lnet/minecraft/world/level/BlockGetter;" + "Lnet/minecraft/core/BlockPos;";
        for (String[] c : new String[][] {{"isSuffocating", at + ")Z", "superSuffocating"}, {"isViewBlocking", at + ")Z", "superViewBlocking"},
                {"isRedstoneConductor", at + ")Z", "superRedstoneConductor"}, {"isValidSpawn", at + "Lnet/minecraft/world/entity/EntityType;)Z", "superValidSpawn"},
                {"getDestroySpeed", at + ")F", "superDestroySpeed"}, {"getLightEmission", "(" + state + ")I", "superLightEmission"},
                {"emissiveRendering", "(" + state + ")Z", "superEmissiveRendering"}, {"hasPostProcess", at + ")Z", "superHasPostProcess"},
                {"getMaterial", "(" + state + ")Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyMaterial1192;", "superMaterial"}}) {
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "mod/Ore";
            node.superName = block;
            MethodNode m = new MethodNode(ACC_PRIVATE, "base", c[1], null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            int slot = 1;
            for (Type t : Type.getArgumentTypes(c[1])) m.instructions.add(new VarInsnNode(ALOAD, slot++));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, block, c[0], c[1], false));
            m.instructions.add(new InsnNode(Type.getReturnType(c[1]).getOpcode(IRETURN)));
            m.maxStack = m.maxLocals = slot;
            node.methods.add(m);
            Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource("1.15.2"));
            List<String> called = new ArrayList<>();
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi) called.add(mi.name);
            assertTrue(called.contains(c[2]) && !called.contains(c[0]), c[0] + ": " + called);
        }
    }

    /** The properties of a 1.15 block are made, copied and lit by the layer. */
    @Test
    void newPropertiesAreTheOldOnes() {
        String props = "net/minecraft/world/level/block/state/BlockBehaviour$Properties", material = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyMaterial1192;";
        for (String[] c : new String[][] {{"of", material}, {"of", material + "Lnet/minecraft/world/level/material/MapColor;"}, {"of", material + "Lnet/minecraft/world/item/DyeColor;"},
                {"copy", "Lnet/minecraft/world/level/block/Block;"}, {"copy", "Lnet/minecraft/world/level/block/state/BlockBehaviour;"}}) {
            String desc = "(" + c[1] + ")L" + props + ";";
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "mod/Blocks";
            node.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_STATIC, "make", desc, null, null);
            int slot = 0;
            for (Type t : Type.getArgumentTypes(desc)) m.instructions.add(new VarInsnNode(ALOAD, slot++));
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, props, c[0], desc, false));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = m.maxLocals = 2;
            node.methods.add(m);
            Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource("1.15.2"));
            List<String> called = new ArrayList<>();
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi) called.add(mi.owner + "." + mi.name + mi.desc);
            org.junit.jupiter.api.Assertions.assertEquals(List.of(Type.getInternalName(org.kylebeep.legacyconnector.v1_15_2.migrate.Blocks1152.class) + "." + c[0]
                    + desc.replace("(Lnet/minecraft/world/level/block/Block;)", "(Lnet/minecraft/world/level/block/state/BlockBehaviour;)")), called);
        }
    }
}
