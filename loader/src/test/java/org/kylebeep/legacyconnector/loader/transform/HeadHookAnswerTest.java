package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Hooks at the head of methods as 1.7.10 has them: the key each gets, and what the method returned on the hook's answer. */
class HeadHookAnswerTest {
    private interface Body {
        void write(MethodNode m);
    }

    private static final String STACK = "(Lnet/minecraft/item/ItemStack;)";

    private static CoremodHookDiscovery.Hook only(String owner, String name, String desc, int access, Body hook, Body game) {
        ClassNode[] both = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            both[i] = new ClassNode();
            both[i].visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
            MethodNode m = (MethodNode) both[i].visitMethod(access, name, desc, null, null);
            if (i == 1) hook.write(m);
            game.write(m);
        }
        var hooks = CoremodHookDiscovery.hooks(both[0], both[1]);
        assertEquals(1, hooks.size(), hooks.toString());
        return hooks.getFirst();
    }

    /** TileEntityFurnace.isItemFuel: {@code return getItemBurnTime(stack) > 0}. */
    private static CoremodHookDiscovery.Hook fuel(Body afterCall) {
        return only("net/minecraft/tileentity/TileEntityFurnace", "func_145954_b", STACK + "Z", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "fuel", STACK + "Z", false);
            afterCall.write(m);
        }, m -> {
            Label no = new Label(), end = new Label();
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/tileentity/TileEntityFurnace", "func_145952_a", STACK + "I", false);
            m.visitJumpInsn(Opcodes.IFLE, no);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitJumpInsn(Opcodes.GOTO, end);
            m.visitLabel(no);
            m.visitInsn(Opcodes.ICONST_0);
            m.visitLabel(end);
            m.visitInsn(Opcodes.IRETURN);
        });
    }

    private static Body returns(int jump, int constant) {
        return m -> {
            Label go = new Label();
            m.visitJumpInsn(jump, go);
            m.visitInsn(constant);
            m.visitInsn(Opcodes.IRETURN);
            m.visitLabel(go);
        };
    }

    @Test
    void theConstantTheMethodReturnsIsKept() {
        var yes = fuel(returns(Opcodes.IFEQ, Opcodes.ICONST_1));
        assertEquals("net/minecraft/tileentity/TileEntityFurnace.func_145954_b" + STACK + "Z#after:aload 0", yes.site());
        assertEquals("answers:true:1", yes.combineOp());
        assertEquals("answers:false:0", fuel(returns(Opcodes.IFNE, Opcodes.ICONST_0)).combineOp());
        assertEquals("answers:true:0", fuel(returns(Opcodes.IFEQ, Opcodes.ICONST_0)).combineOp());
    }

    @Test
    void theHooksOwnAnswerIsTheMethods() {
        assertEquals("answers:itself", fuel(m -> m.visitInsn(Opcodes.IRETURN)).combineOp());
    }

    /** EntityLivingBase.heal: {@code amount = ForgeEventFactory.onLivingHeal(this, amount)} comes first in the game's own. */
    @Test
    void theAmountHealedAtTheHead() {
        String living = "net/minecraft/entity/EntityLivingBase";
        var h = only(living, "func_70691_i", "(F)V", Opcodes.ACC_PUBLIC, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitVarInsn(Opcodes.FLOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "heal", "(L" + living + ";F)F", false);
            m.visitVarInsn(Opcodes.FSTORE, 1);
        }, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitVarInsn(Opcodes.FLOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraftforge/event/ForgeEventFactory", "onLivingHeal", "(L" + living + ";F)F", false);
            m.visitVarInsn(Opcodes.FSTORE, 1);
            m.visitInsn(Opcodes.RETURN);
        });
        assertEquals(living + ".func_70691_i(F)V#after:fload 1", h.site());
        assertEquals("", h.combineOp());
    }

    /** World.setBlock begins with a look at x; BlockCactus.canBlockStay with the world and x. */
    @Test
    void placingABlockAndTheCactus() {
        String world = "net/minecraft/world/World", block = "Lnet/minecraft/block/Block;";
        var set = only(world, "func_147465_d", "(III" + block + "II)Z", Opcodes.ACC_PUBLIC, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            for (int i = 1; i < 4; i++) m.visitVarInsn(Opcodes.ILOAD, i);
            m.visitVarInsn(Opcodes.ALOAD, 4);
            m.visitVarInsn(Opcodes.ILOAD, 5);
            m.visitVarInsn(Opcodes.ILOAD, 6);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "place", "(L" + world + ";III" + block + "II)Z", false);
            returns(Opcodes.IFEQ, Opcodes.ICONST_0).write(m);
        }, m -> {
            m.visitVarInsn(Opcodes.ILOAD, 1);
            m.visitLdcInsn(-30000000);
            m.visitInsn(Opcodes.POP2);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        });
        assertEquals(world + ".func_147465_d(III" + block + "II)Z#after:iload 1", set.site());
        assertEquals("answers:true:0", set.combineOp());
        var stay = only("net/minecraft/block/BlockCactus", "func_149718_j", "(L" + world + ";III)Z", Opcodes.ACC_PUBLIC, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitVarInsn(Opcodes.ILOAD, 2);
            m.visitVarInsn(Opcodes.ILOAD, 3);
            m.visitVarInsn(Opcodes.ILOAD, 4);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "stays", "(L" + world + ";III)Z", false);
            returns(Opcodes.IFEQ, Opcodes.ICONST_1).write(m);
        }, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitVarInsn(Opcodes.ILOAD, 2);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.ISUB);
            m.visitVarInsn(Opcodes.ILOAD, 3);
            m.visitVarInsn(Opcodes.ILOAD, 4);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, world, "func_147439_a", "(III)" + block, false);
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        });
        assertEquals("net/minecraft/block/BlockCactus.func_149718_j(L" + world + ";III)Z#after:iload 2", stay.site());
        assertEquals("answers:true:1", stay.combineOp());
    }
}
