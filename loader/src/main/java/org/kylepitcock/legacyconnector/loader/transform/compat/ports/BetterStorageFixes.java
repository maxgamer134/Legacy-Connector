package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: BetterStorage 0.14 (1.7.10). */
final class BetterStorageFixes {
    private BetterStorageFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of("net/mcft/betterstorage/misc/ChristmasEventHandler", "The Christmas present event runs every year with the 2014 presents (only 2014 had a present list, so it never ran again)", (c, a) -> {
                    MethodNode m = a.method("getItemsForYear");
                    if (m == null || !m.desc.startsWith("(I")) return false;
                    AbstractInsnNode[] r = one(m, load(Opcodes.ILOAD, 0), i -> i.getOpcode() == Opcodes.LOOKUPSWITCH || i.getOpcode() == Opcodes.TABLESWITCH);
                    if (r == null || one(m, intConst(2014)) != null || one(m, call("getItemsFor2014")) == null) return false;
                    replace(m, r[0], new IntInsnNode(Opcodes.SIPUSH, 2014));
                    return true;
                }));
    }
}
