package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** {@code if (Hooks.x(this)) return false;} at the head of 1.12.2's MobSpawnerBaseLogic.isActivated and EntityItem.attackEntityFrom: the key and what the method returns. */
class ConditionAtHead1122Test {
    private static CoremodHookDiscovery.Hook hook(boolean spawner, int jump, int constant) {
        String owner = spawner ? "net/minecraft/tileentity/MobSpawnerBaseLogic" : "net/minecraft/entity/item/EntityItem";
        String desc = spawner ? "()Z" : "(Lnet/minecraft/util/DamageSource;F)Z";
        ClassNode[] both = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            both[i] = new ClassNode();
            both[i].visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
            MethodNode m = (MethodNode) both[i].visitMethod(Opcodes.ACC_PUBLIC, spawner ? "func_98279_f" : "func_70097_a", desc, null, null);
            if (i == 1) {
                Label go = new Label();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "x", "(L" + owner + ";)Z", false);
                m.visitJumpInsn(jump, go);
                m.visitInsn(constant);
                m.visitInsn(Opcodes.IRETURN);
                m.visitLabel(go);
            }
            if (spawner) spawner(m, owner);
            else item(m, owner);
        }
        var hooks = CoremodHookDiscovery.hooks(both[0], both[1]);
        assertEquals(1, hooks.size(), hooks.toString());
        return hooks.getFirst();
    }

    /** getSpawnerPosition, then isAnyPlayerWithinRangeAt. */
    private static void spawner(MethodNode m, String owner) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "func_177221_b", "()Lnet/minecraft/util/math/BlockPos;", false);
        m.visitVarInsn(Opcodes.ASTORE, 1);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "func_98271_a", "()Lnet/minecraft/world/World;", false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/World", "func_175636_b", "(Lnet/minecraft/util/math/BlockPos;)Z", false);
        m.visitInsn(Opcodes.IRETURN);
    }

    /** {@code if (world.isRemote || isDead) return false;} comes first in the game's own. */
    private static void item(MethodNode m, String owner) {
        Label stop = new Label(), go = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, owner, "field_70170_p", "Lnet/minecraft/world/World;");
        m.visitFieldInsn(Opcodes.GETFIELD, "net/minecraft/world/World", "field_72995_K", "Z");
        m.visitJumpInsn(Opcodes.IFNE, stop);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, owner, "field_70128_L", "Z");
        m.visitJumpInsn(Opcodes.IFEQ, go);
        m.visitLabel(stop);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(go);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
    }

    @ParameterizedTest
    @CsvSource({"true, true, 0, answers:true:0", "true, false, 0, answers:false:0", "true, true, 1, answers:true:1",
        "false, true, 0, answers:true:0", "false, false, 0, answers:false:0"})
    void theHookIsKeptWithWhatTheMethodReturnsOnIt(boolean spawner, boolean onTrue, int constant, String op) {
        var h = hook(spawner, onTrue ? Opcodes.IFEQ : Opcodes.IFNE, constant == 0 ? Opcodes.ICONST_0 : Opcodes.ICONST_1);
        assertEquals(spawner ? "net/minecraft/tileentity/MobSpawnerBaseLogic.func_98279_f()Z#after:aload 0"
                : "net/minecraft/entity/item/EntityItem.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:aload 0", h.site());
        assertEquals(op, h.combineOp());
    }
}
