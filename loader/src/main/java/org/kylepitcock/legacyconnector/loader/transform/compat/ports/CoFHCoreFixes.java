package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: CoFH Core 3.x (1.7.10). */
final class CoFHCoreFixes {
    private CoFHCoreFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        for (String cmd : new String[] {"CommandCountBlock", "CommandClearBlock", "CommandReplaceBlock"}) {
            all.add(PortFix.of("cofh/core/command/" + cmd, "/cofh " + cmd.substring(7).toLowerCase() + "s counts the blocks in the box (one short on each side before) and reaches the world's full height (not only y 0-255)", (c, a) -> {
                MethodNode m = a.method("handleCommand");
                AbstractInsnNode[] vol = one(m, op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.LSUB),
                        op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.LSUB), op(Opcodes.LMUL),
                        op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.ILOAD), op(Opcodes.I2L), op(Opcodes.LSUB), op(Opcodes.LMUL));
                List<AbstractInsnNode[]> tops = find(m, intConst(255));
                if (vol == null || tops.isEmpty()) return false;
                for (int k : new int[] {4, 9, 15}) after(m, vol[k], insn(Opcodes.LCONST_1), insn(Opcodes.LADD));
                for (AbstractInsnNode[] t : tops) {
                    replace(m, t[0], aload(1), hook("PortHooks", "topY", "(" + a.mcDesc("net/minecraft/command/ICommandSender") + ")I"));
                }
                grow(m, 2, 0);
                return true;
            }));
        }
        return all;
    }
}
