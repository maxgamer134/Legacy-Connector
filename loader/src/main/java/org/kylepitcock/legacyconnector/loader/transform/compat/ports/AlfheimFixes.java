package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: Alfheim build 67 (1.7.10). */
final class AlfheimFixes {
    private static final String P = "alfheim/common/";
    private static final String HOOKS = "AlfheimHooks";

    private AlfheimFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "item/material/ItemElvenResource", "A kudzu seed is used up only when a real player plants it (a deployer's fake player used it up and planted nothing)", (c, a) -> {
                    MethodNode m = a.method("onItemUse");
                    if (m == null) return false;
                    AbstractInsnNode[] check = one(m, field(Opcodes.GETSTATIC, "Companion"), op(Opcodes.ALOAD), call("isTruePlayer"));
                    AbstractInsnNode[] startup = one(m, call("startup"));
                    if (check == null || startup == null) return false;
                    List<AbstractInsnNode> order = code(m);
                    int from = order.indexOf(startup[0]);
                    AbstractInsnNode[] use = null;
                    for (AbstractInsnNode[] r : find(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "stackSize"), op(Opcodes.ISTORE), op(Opcodes.ALOAD), op(Opcodes.ILOAD),
                            op(Opcodes.ICONST_M1), op(Opcodes.IADD), field(Opcodes.PUTFIELD, "stackSize"))) {
                        if (order.indexOf(r[0]) > from) {
                            use = r;
                            break;
                        }
                    }
                    if (use == null) return false;
                    FieldInsnNode companion = (FieldInsnNode) check[0];
                    MethodInsnNode isTrue = (MethodInsnNode) check[2];
                    replace(m, use[5], new FieldInsnNode(Opcodes.GETSTATIC, companion.owner, companion.name, companion.desc), aload(((VarInsnNode) check[1]).var),
                            new MethodInsnNode(isTrue.getOpcode(), isTrue.owner, isTrue.name, isTrue.desc, isTrue.itf), hook(HOOKS, "kudzuSeedUse", "(Z)I"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "item/material/ItemElvenResource", "Widening a rift with an empty shard updates clients (its metadata was set with flag 0, so clients kept the old pull range)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ICONST_0), call("setBlockMetadataWithNotify"))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || find(in, field(Opcodes.GETSTATIC, "RiftShardEmpty")).isEmpty()) return false;
                    replace(in, found[4], insn(Opcodes.ICONST_2));
                    return true;
                }),
                PortFix.of(P + "block/colored/rainbow/BlockRainbowGrass", "Bone meal on Bifrost grass grows a double plant only with free space above (the top half overwrote the block there)", (c, a) -> {
                    MethodNode m = a.method("fertilize");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, callOn("Block", "canPlaceBlockAt"));
                    if (r == null) return false;
                    MethodInsnNode n = (MethodInsnNode) r[0];
                    replace(m, n, hook(HOOKS, "doublePlantFits", "(" + a.mcDesc("net/minecraft/block/Block") + n.desc.substring(1)));
                    return true;
                }),
                PortFix.of(P + "integration/tinkersconstruct/modifier/AModNatural", "Tinkers mana generation runs 10x slower from the inventory, as meant (ticks % delay * slowdown was 0 whenever ticks % delay was)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, op(Opcodes.IREM), op(Opcodes.ILOAD), op(Opcodes.IMUL), op(Opcodes.IFNE))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || find(in, field("ticksExisted")).isEmpty()) return false;
                    remove(in, found[0]);
                    replace(in, found[2], hook(HOOKS, "everyNth", "(III)I"));
                    grow(in, 1, 0);
                    return true;
                }),
                PortFix.of(P + "entity/EntityLolicorn", "A landing Lolicorn plays the step sound of the block below it (the lookup used its yaw as a height)", (c, a) -> {
                    MethodNode m = a.method("fall", "(F)V");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "prevRotationYaw"), op(Opcodes.F2D), op(Opcodes.DSUB));
                    if (r == null) return false;
                    remove(m, r[0], r[1], r[2], r[3]);
                    return true;
                }),
                PortFix.of(P + "block/colored/rainbow/BlockRainbowDoubleGrass", "The aurora tall grass's top half takes its colour at its own position (it used the block above)", (c, a) -> {
                    MethodNode m = a.method("colorMultiplier");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ILOAD), op(Opcodes.ICONST_1), op(Opcodes.IADD), op(Opcodes.ILOAD), call("getBlockColor"));
                    if (r == null) return false;
                    remove(m, r[1], r[2]);
                    return true;
                }),
                PortFix.of(P + "entity/EntityElf", "Clicking an elf no longer swallows the click when nothing happens", (c, a) -> {
                    MethodNode m = a.method("interact");
                    if (m == null || find(m, op(Opcodes.IRETURN)).size() != 2 || find(m, call("checkNotNullParameter")).size() != 1 || code(m).size() > 12) return false;
                    beforeReturns(m, () -> new AbstractInsnNode[] {insn(Opcodes.POP), insn(Opcodes.ICONST_0)});
                    return true;
                }),
                PortFix.of(P + "core/asm/hook/AlfheimHookHandler", "Ragnarok summer grass spreads to blocks open to the sky (the precipitation height was compared with z instead of y)", (c, a) -> {
                    MethodNode in = null;
                    for (MethodNode m : c.methods) {
                        if (m.name.equals("updateTick") && m.desc.startsWith("(Lvazkii/botania/common/block/BlockAltGrass;")) in = m;
                    }
                    if (in == null) return false;
                    AbstractInsnNode[] r = one(in, op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), call("getPrecipitationHeight"), op(Opcodes.ILOAD), op(Opcodes.IF_ICMPGT));
                    if (r == null) return false;
                    int x = ((VarInsnNode) r[1]).var, z = ((VarInsnNode) r[2]).var;
                    if (((VarInsnNode) r[4]).var != z || z != x + 2) return false;
                    // i, j, k are stored one after another: j sits between them
                    List<Integer> stores = new ArrayList<>();
                    for (AbstractInsnNode i : code(in)) if (i.getOpcode() == Opcodes.ISTORE) stores.add(((VarInsnNode) i).var);
                    if (!stores.contains(x + 1)) return false;
                    ((VarInsnNode) r[4]).var = x + 1;
                    return true;
                }),
                PortFix.of(P + "core/asm/hook/fixes/GodAttributesHooks", "A Terra Truncator whose Sif power Ragnarok blocks still fells trees with Botania's range 32 (only the Sif ring's 64 goes; it felled nothing)", (c, a) -> {
                    MethodNode in = null;
                    for (MethodNode m : c.methods) {
                        if (m.name.equals("breakOtherBlock") && m.desc.startsWith("(Lvazkii/botania/common/item/equipment/tool/terrasteel/ItemTerraAxe;")) {
                            if (in != null) return false;
                            in = m;
                        }
                    }
                    if (in == null) return false;
                    AbstractInsnNode[] gate = one(in, field(Opcodes.GETSTATIC, "INSTANCE"), call("getBlockedPowers"), op(Opcodes.ICONST_1), op(Opcodes.BALOAD), op(Opcodes.IFNE));
                    AbstractInsnNode[] ring = one(in, field(Opcodes.GETSTATIC, "Companion"), op(Opcodes.ALOAD), call("getSifRing"), op(Opcodes.IFNULL), intConst(64), op(Opcodes.GOTO), intConst(32));
                    if (gate == null || ring == null || find(in, call("addBlockSwapper")).size() != 1 || find(in, call("shouldBreak")).size() != 1) return false;
                    FieldInsnNode handler = (FieldInsnNode) gate[0];
                    MethodInsnNode powers = (MethodInsnNode) gate[1];
                    // the felling itself no longer depends on Sif; the Sif ring counts only while Sif is not blocked
                    replace(in, gate[3], insn(Opcodes.POP), insn(Opcodes.ICONST_0));
                    remove(in, gate[2]);
                    after(in, ring[2], new FieldInsnNode(Opcodes.GETSTATIC, handler.owner, handler.name, handler.desc),
                            new MethodInsnNode(powers.getOpcode(), powers.owner, powers.name, powers.desc, powers.itf), insn(Opcodes.ICONST_1), insn(Opcodes.BALOAD),
                            hook(HOOKS, "unlessBlocked", "(Ljava/lang/Object;Z)Ljava/lang/Object;"));
                    grow(in, 3, 0);
                    return true;
                }),
                PortFix.of(P + "core/asm/hook/extender/ItemAuraRingExtender", "Botania's Bands of Aura never pay mana a tool asks for (they hold endless mana, so tools ran for free from them)", (c, a) -> {
                    MethodNode m = a.method("canExportManaToItem");
                    if (m == null || (m.access & Opcodes.ACC_STATIC) == 0 || Type.getArgumentTypes(m.desc).length != 3 || !m.desc.endsWith(")Z")) return false;
                    if (code(m).size() > 6 || find(m, op(Opcodes.ICONST_1), op(Opcodes.IRETURN)).size() != 1) return false;
                    delegate(m, HOOKS, "auraRingExports", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z");
                    return true;
                }),
                PortFix.of(P + "item/equipment/bauble/ItemAuraRingAlfheim", "Alfheim's aura rings never pay mana a tool asks for (they hold endless mana, so tools ran for free from them)", (c, a) -> {
                    MethodNode m = a.method("canExportManaToItem");
                    if (m == null || (m.access & Opcodes.ACC_STATIC) != 0 || Type.getArgumentTypes(m.desc).length != 2 || !m.desc.endsWith(")Z")) return false;
                    if (code(m).size() != 2 || find(m, op(Opcodes.ICONST_1), op(Opcodes.IRETURN)).size() != 1) return false;
                    delegate(m, HOOKS, "auraRingExports", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z");
                    return true;
                }));
    }
}
