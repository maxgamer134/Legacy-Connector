package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: Rival Rebels (1.7.10). */
final class RivalRebelsFixes {
    private static final String P = "assets/rivalrebels/";
    private static final String HOOKS = "RivalRebelsHooks";

    private RivalRebelsFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "common/entity/EntityB2Spirit", "A B2 Spirit on its own target comes in along its heading (a zero offset gave NaN motion and ran the server out of memory)", (c, a) -> {
                    MethodNode m = a.method("startBombRun", "(DD)V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.DCONST_1), load(Opcodes.DLOAD, 1), load(Opcodes.DLOAD, 1), op(Opcodes.DMUL), load(Opcodes.DLOAD, 3),
                            load(Opcodes.DLOAD, 3), op(Opcodes.DMUL), op(Opcodes.DADD), call("sqrt"));
                    if (r == null) return false;
                    before(m, r[0],
                            aload(0), new VarInsnNode(Opcodes.DLOAD, 1), new VarInsnNode(Opcodes.DLOAD, 3), hook(HOOKS, "runX", "(Ljava/lang/Object;DD)D"),
                            new VarInsnNode(Opcodes.DSTORE, 1),
                            aload(0), new VarInsnNode(Opcodes.DLOAD, 1), new VarInsnNode(Opcodes.DLOAD, 3), hook(HOOKS, "runZ", "(Ljava/lang/Object;DD)D"),
                            new VarInsnNode(Opcodes.DSTORE, 3));
                    grow(m, 5, 0);
                    return true;
                }),
                PortFix.of(P + "common/entity/EntityB2Spirit", "A reloaded B2 Spirit restarts its run with the z offset (it passed the y offset)", (c, a) -> {
                    MethodNode m = a.method("readEntityFromNBT");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "ty"), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "posY"), op(Opcodes.DSUB), op(Opcodes.DSTORE),
                            op(Opcodes.ALOAD), op(Opcodes.DLOAD), op(Opcodes.DLOAD), call("startBombRun"));
                    if (r == null || !a.hasField("tz")) return false;
                    ((FieldInsnNode) r[0]).name = "tz";
                    ((FieldInsnNode) r[2]).name = "posZ";
                    return true;
                }),
                PortFix.of(P + "common/core/RivalRebelsTranslations", "The Tsar Bomba, Theoretical Tsar Bomba, Antimatter Bomb, Tachyon Bomb, Force Field and Meltdown blocks have English names (they showed their raw keys)", (c, a) -> {
                    MethodNode m = a.method("registerLanguage", "()V");
                    if (m == null || find(m, field(Opcodes.GETSTATIC, "tsarbombablock")).size() > 0) return false;
                    if (find(m, call("addStringLocalization")).isEmpty()) return false;
                    AbstractInsnNode last = code(m).get(code(m).size() - 1);
                    if (last.getOpcode() != Opcodes.RETURN) return false;
                    before(m, last, new LdcInsnNode(Type.getObjectType("assets/rivalrebels/RivalRebels")), hook(HOOKS, "missingNames", "(Ljava/lang/Class;)V"));
                    m.maxStack = Math.max(m.maxStack, 1);
                    return true;
                }));
    }
}
