package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** MOD-SPECIFIC FIXES: Thermal Dynamics 1.2.x (1.7.10). */
final class ThermalDynamicsFixes {
    private static final String P = "cofh/thermaldynamics/";
    private static final String HOOKS = "ThermalDynamicsHooks";

    private ThermalDynamicsFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "duct/item/ItemGrid", "Item duct grids tick once per tick (tickGrid called its parent twice)", (c, a) -> {
                    MethodNode m = a.method("tickGrid", "()V");
                    List<AbstractInsnNode[]> calls = find(m, op(Opcodes.ALOAD), call("tickGrid", "()V"));
                    if (calls.size() != 2 || calls.get(1)[1].getOpcode() != Opcodes.INVOKESPECIAL) return false;
                    remove(m, calls.get(1));
                    return true;
                }),
                PortFix.of(P + "duct/item/TravelingItem", "Items in item ducts keep their 'going to stuff' state across a save (written as gts, read as goingToStuff)", (c, a) -> {
                    int n = 0;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc("goingToStuff"), call("getBoolean"))) {
                            ((org.objectweb.asm.tree.LdcInsnNode) r[0]).cst = "gts";
                            n++;
                        }
                    }
                    return n > 0;
                }),
                PortFix.of(P + "duct/fluid/TileFluidDuctFragile", "Fragile fluid ducts sync their temperature tint (the change test overwrote the new value with the old one)", (c, a) -> {
                    MethodNode m = a.method("sendOpaqueTempPacket", "()V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "prevTemperature"), op(Opcodes.ISTORE));
                    if (r == null) return false;
                    FieldInsnNode get = (FieldInsnNode) r[1];
                    int temp = ((org.objectweb.asm.tree.VarInsnNode) r[2]).var;
                    replace(m, r[1], iload(temp));
                    replace(m, r[2], new FieldInsnNode(Opcodes.PUTFIELD, get.owner, get.name, get.desc));
                    return true;
                }),
                PortFix.of(P + "duct/energy/EnergyGrid", "An energy duct re-added to a grid gives its stored share once (it kept it and gave it again: an energy dupe)", (c, a) -> {
                    MethodNode m = a.method("addNode");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "energyForGrid"), call("modifyEnergyStored"));
                    if (r == null) return false;
                    FieldInsnNode get = (FieldInsnNode) r[1];
                    after(m, r[2], aload(((org.objectweb.asm.tree.VarInsnNode) r[0]).var), insn(Opcodes.ICONST_0),
                            new FieldInsnNode(Opcodes.PUTFIELD, get.owner, get.name, get.desc));
                    return true;
                }),
                PortFix.of(P + "block/AttachmentRegistry", "An unknown duct attachment id in a save reads as no attachment instead of breaking the chunk", (c, a) -> {
                    MethodNode m = a.method("createAttachment");
                    return throwTo(m, insn(Opcodes.ACONST_NULL), insn(Opcodes.ARETURN));
                }),
                PortFix.of(P + "duct/item/TileItemDuct", "getStuffedSide returns side 0 when no side is stuffed instead of throwing", (c, a) -> {
                    MethodNode m = a.method("getStuffedSide", "()B");
                    return throwTo(m, insn(Opcodes.ICONST_0), insn(Opcodes.IRETURN));
                }),
                PortFix.of(P + "duct/entity/EntityTransport", "A viaduct rider saved without a position loads with none (it drops off) instead of flying to 0,0,0", (c, a) -> {
                    MethodNode m = a.method("readEntityFromNBT");
                    AbstractInsnNode[] r = one(m, call("<init>", "(III)V"), field(Opcodes.PUTFIELD, "pos"));
                    if (r == null) return false;
                    FieldInsnNode put = (FieldInsnNode) r[1];
                    String tag = a.mcDesc("net/minecraft/nbt/NBTTagCompound");
                    after(m, r[1], aload(0), aload(1), aload(0), new FieldInsnNode(Opcodes.GETFIELD, put.owner, put.name, put.desc),
                            hook(HOOKS, "transportPos", "(" + tag + "Ljava/lang/Object;)Ljava/lang/Object;"),
                            new TypeInsnNode(Opcodes.CHECKCAST, org.objectweb.asm.Type.getType(put.desc).getInternalName()),
                            new FieldInsnNode(Opcodes.PUTFIELD, put.owner, put.name, put.desc));
                    grow(m, 3, 0);
                    return true;
                }),
                PortFix.of(P + "duct/attachments/filter/FilterLogic", "A filter saved without its flags keeps the default flags (it became an empty whitelist that moved nothing)", (c, a) -> {
                    MethodNode m = a.method("readFromNBT");
                    AbstractInsnNode[] r = one(m, ldc("Flags"), call("getByte"), call("handleFlagByte"));
                    if (r == null) return false;
                    replace(m, r[1], aload(0), hook(HOOKS, "filterFlags", "(" + a.mcDesc("net/minecraft/nbt/NBTTagCompound")
                            + "Ljava/lang/String;Ljava/lang/Object;)B"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "duct/attachments/filter/FilterLogic", "A filter or servo saved without its levels gets its tier's limits (a basic servo took the raw default of 64 items a trip, over its tier's 4)", (c, a) -> {
                    MethodNode m = a.method("readFromNBT");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "levels"), op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "defaultLevels"),
                            op(Opcodes.ILOAD), op(Opcodes.IALOAD), op(Opcodes.IASTORE));
                    AbstractInsnNode[] min = one(m, field(Opcodes.GETSTATIC, "minLevels"), load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "type"), op(Opcodes.AALOAD));
                    AbstractInsnNode[] max = one(m, field(Opcodes.GETSTATIC, "maxLevels"), load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "type"), op(Opcodes.AALOAD));
                    if (r == null || min == null || max == null) return false;
                    int i = ((VarInsnNode) r[2]).var;
                    if (((VarInsnNode) r[4]).var != i) return false;
                    FieldInsnNode mins = (FieldInsnNode) min[0], maxs = (FieldInsnNode) max[0], type = (FieldInsnNode) min[2];
                    // levels[i] = max(minLevels[type][i], min(maxLevels[type][i], defaultLevels[i])), as initLevels sets a new one
                    after(m, r[5],
                            new FieldInsnNode(Opcodes.GETSTATIC, maxs.owner, maxs.name, maxs.desc), aload(0), new FieldInsnNode(Opcodes.GETFIELD, type.owner, type.name, type.desc),
                            insn(Opcodes.AALOAD), iload(i), insn(Opcodes.IALOAD), new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(II)I", false),
                            new FieldInsnNode(Opcodes.GETSTATIC, mins.owner, mins.name, mins.desc), aload(0), new FieldInsnNode(Opcodes.GETFIELD, type.owner, type.name, type.desc),
                            insn(Opcodes.AALOAD), iload(i), insn(Opcodes.IALOAD), new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(II)I", false));
                    grow(m, 3, 0);
                    return true;
                }),
                PortFix.of(P + "duct/item/ItemGrid", "Each item duct grid runs only its own servos' sends (the list was static, shared by every grid in every world)", (c, a) -> {
                    MethodNode clinit = a.method("<clinit>");
                    MethodNode tick = a.method("tickGrid", "()V");
                    if (clinit == null || tick == null) return false;
                    List<AbstractInsnNode[]> uses = find(tick, i -> i.getOpcode() == Opcodes.GETSTATIC && i instanceof FieldInsnNode f && f.owner.equals(c.name)
                            && f.name.equals("toTick") && f.desc.equals("Ljava/util/ArrayList;"));
                    if (uses.isEmpty()) return false;
                    for (MethodNode other : c.methods) {
                        if (other == tick || other == clinit) continue;
                        if (!find(other, field("toTick")).isEmpty()) return false; // another use this fix does not know
                    }
                    // the servos queue on the same per-grid lists once this class is patched (ServoItem fix, ThermalDynamicsHooks.servoToTick)
                    head(clinit, hook(HOOKS, "itemGridPatched", "()V"));
                    for (AbstractInsnNode[] u : uses) replace(tick, u[0], aload(0), hook(HOOKS, "gridToTick", "(Ljava/lang/Object;)Ljava/util/ArrayList;"));
                    grow(tick, 1, 0);
                    return true;
                }),
                PortFix.of(P + "duct/attachments/servo/ServoItem", "A servo queues its send on its own duct grid (it went on the static list shared by every grid)", (c, a) -> {
                    MethodNode m = a.method("tick", "(I)V");
                    AbstractInsnNode[] r = one(m, i -> i.getOpcode() == Opcodes.GETSTATIC && i instanceof FieldInsnNode f && f.owner.equals(P + "duct/item/ItemGrid")
                            && f.name.equals("toTick"), load(Opcodes.ALOAD, 0), call("add", "(Ljava/lang/Object;)Z"), op(Opcodes.POP));
                    if (r == null) return false;
                    replace(m, r[0], aload(0), hook(HOOKS, "servoToTick", "(Ljava/lang/Object;)Ljava/util/ArrayList;"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "duct/entity/TileTransportDuctCrossover", "Linking a viaduct crossover gives up after 100000 long-range ducts (a closed loop of them searched forever and hung the server)", (c, a) -> {
                    MethodNode m = a.method("openGui");
                    AbstractInsnNode[] loop = one(m, op(Opcodes.ILOAD), op(Opcodes.ICONST_M1), op(Opcodes.IF_ICMPEQ), op(Opcodes.IINC));
                    if (loop == null) return false;
                    int dir = ((VarInsnNode) loop[0]).var;
                    int steps = ((org.objectweb.asm.tree.IincInsnNode) loop[3]).var;
                    if (((org.objectweb.asm.tree.IincInsnNode) loop[3]).incr != 1) return false;
                    List<AbstractInsnNode> order = code(m);
                    AbstractInsnNode[] next = null;
                    for (AbstractInsnNode[] n : find(m, op(Opcodes.ALOAD), load(Opcodes.ILOAD, dir), call("nextDirection", "(B)B"), op(Opcodes.ISTORE))) {
                        if (order.indexOf(n[0]) > order.indexOf(loop[3]) && ((VarInsnNode) n[3]).var == dir) {
                            if (next != null) return false;
                            next = n;
                        }
                    }
                    if (next == null) return false;
                    after(m, next[2], iload(steps), hook(HOOKS, "crossoverStep", "(BI)B"));
                    grow(m, 1, 0);
                    return true;
                }));
    }
}
