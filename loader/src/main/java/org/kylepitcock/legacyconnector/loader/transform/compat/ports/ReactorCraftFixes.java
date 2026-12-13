package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** MOD-SPECIFIC FIXES: ReactorCraft (Reika, 1.7.10). */
final class ReactorCraftFixes {
    private static final String P = "Reika/ReactorCraft/";
    private static final String HOOKS = "ReactorCraftHooks";

    private ReactorCraftFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.add(PortFix.of(P + "Blocks/BlockReactorTile", "The sodium boiler hands back an empty can for a sodium can (it gave an empty bucket)", (c, a) -> {
            MethodNode m = a.method("onBlockActivated");
            if (m == null) return false;
            AbstractInsnNode fill = null;
            for (AbstractInsnNode i : code(m)) {
                if (i instanceof MethodInsnNode call && call.name.equals("addLiquid") && call.owner.endsWith("/TileEntitySodiumHeater")) {
                    if (fill != null) return false;
                    fill = i;
                }
            }
            if (fill == null) return false;
            AbstractInsnNode bucket = fill;
            while (bucket != null && !(bucket instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && f.name.equals("bucket"))) bucket = bucket.getNext();
            if (bucket == null) return false;
            AbstractInsnNode dup = prev(bucket), make = dup == null ? null : prev(dup), init = next(bucket);
            if (dup == null || dup.getOpcode() != Opcodes.DUP || !(make instanceof TypeInsnNode n) || n.getOpcode() != Opcodes.NEW
                    || !(init instanceof MethodInsnNode ctor) || !ctor.name.equals("<init>")) return false;
            String stack = n.desc;
            remove(m, make, dup);
            replace(m, bucket, new FieldInsnNode(Opcodes.GETSTATIC, P + "Auxiliary/ReactorStacks", "emptycan", "L" + stack + ";"));
            replace(m, init, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, stack, "copy", "()L" + stack + ";", false));
            return true;
        }));
        all.add(PortFix.of(P + "Blocks/BlockDuct", "A charged magnetic pipe's arc starts at the pipe (it started at the aim offset, near the world origin)", (c, a) -> {
            MethodNode m = a.method("onEntityCollidedWithBlock");
            if (m == null) return false;
            String[] aims = {"getAimX", "getAimY", "getAimZ"};
            for (int k = 0; k < 3; k++) {
                AbstractInsnNode[] r = one(m, call(aims[k], "()F"), op(Opcodes.F2D));
                if (r == null) return false;
                after(m, r[1], iload(2 + k), insn(Opcodes.I2D), insn(Opcodes.DADD));
            }
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Items/ItemBlockLampMulti", "The creative tab's full tritium lamps hold ReactorCraft's tritium (\"rc tritium\"; they asked for \"tritium\")", (c, a) -> {
            MethodNode m = a.method("getSubItems");
            AbstractInsnNode[] r = one(m, ldc("tritium"), call("getFluid"));
            if (r == null) return false;
            replace(m, r[0], new LdcInsnNode("rc tritium"));
            return true;
        }));
        all.add(PortFix.of(P + "Blocks/BlockTritiumLamp$TileEntityTritiumLamp", "Only a lit tritium lamp ages (a never-lit lamp counted its lifespan from world time 0)", (c, a) -> {
            MethodNode m = a.method("updateEntity", "()V");
            AbstractInsnNode[] r = one(m, call("getTotalWorldTime"), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "createdTime"), op(Opcodes.LSUB));
            if (r == null) return false;
            replace(m, r[3], hook(HOOKS, "lampAge", "(JJ)J"));
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/TileEntityHeatPipe", "A heat pipe adds heat to a RotaryCraft heat part's own temperature (it set the part to ambient + the moved heat; BUGS.md #2563)", (c, a) -> {
            MethodNode m = a.method("balanceHeat");
            AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), op(Opcodes.POP), load(Opcodes.DLOAD, 18), load(Opcodes.ALOAD, 7), call("getTemperatureForHeat"),
                    op(Opcodes.ISTORE), load(Opcodes.ALOAD, 7), op(Opcodes.ILOAD), load(Opcodes.ALOAD, 7), call("getAmbientTemperature", "()I"), op(Opcodes.IADD),
                    call("setTemperature", "(I)V"));
            if (r == null) return false;
            before(m, r[0], aload(7), new org.objectweb.asm.tree.VarInsnNode(Opcodes.DLOAD, 18), hook(HOOKS, "heatMove", "(Ljava/lang/Object;D)D"),
                    new org.objectweb.asm.tree.VarInsnNode(Opcodes.DSTORE, 18),
                    // the removed code stored the moved temperature in local 20 (an int); the method's later stack map frames still
                    // declare it, so it keeps an int, or the class fails verification and every heat pipe and steam line loses its tile entity
                    insn(Opcodes.ICONST_0), new org.objectweb.asm.tree.VarInsnNode(Opcodes.ISTORE, 20));
            remove(m, r);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/HTGR/TileEntityPebbleBed", "A pebble bed reactor's size is counted fresh from the beds linked within 3 blocks (the merged arrangement was never split when beds were removed; BUGS.md #2559)", (c, a) -> {
            MethodNode m = a.method("getReactorSize", "()I");
            if (m == null || one(m, call("getSize", "()I")) == null) return false;
            delegate(m, HOOKS, "pebbleSize", "(Ljava/lang/Object;)I");
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/ReactorControlLayout", "The CPU's control rod layout reads rods live from the world (the client copy held none, SCRAM and retract-all crashed on removed rods; BUGS.md #3108, #1430)", (c, a) -> {
            String world = a.mcDesc("net/minecraft/world/World");
            String rodDesc = "(Ljava/lang/Object;Ljava/lang/Object;" + world + ")Ljava/lang/Object;";
            MethodNode rel = a.method("getControlRodAtRelativePosition"), abs = a.method("getControlRodAtAbsolutePosition");
            MethodNode scram = a.method("SCRAM", "()V"), count = a.method("countLoweredRods", "()I"), all2 = a.method("getAllRods");
            AbstractInsnNode[] relGet = one(rel, callOn("TileEntityCache", "get"));
            AbstractInsnNode[] absGet = one(abs, callOn("TileEntityCache", "get"));
            AbstractInsnNode[] scramGet = one(scram, callOn("TileEntityCache", "get"));
            AbstractInsnNode[] drop = one(scram, call("drop", "(Z)V"));
            AbstractInsnNode[] countGet = one(count, callOn("TileEntityCache", "get"));
            AbstractInsnNode[] active = one(count, call("isActive", "()Z"));
            AbstractInsnNode[] values = one(all2, callOn("TileEntityCache", "values"));
            if (relGet == null || absGet == null || scramGet == null || drop == null || countGet == null || active == null || values == null) return false;
            for (MethodNode m : new MethodNode[] {rel, abs}) {
                AbstractInsnNode get = m == rel ? relGet[0] : absGet[0];
                if (!m.desc.startsWith("(" + world)) return false;
                before(m, get, aload(1));
                replace(m, get, hook(HOOKS, "liveRod", rodDesc));
                grow(m, 1, 0);
            }
            for (MethodNode m : new MethodNode[] {scram, count}) {
                AbstractInsnNode get = m == scram ? scramGet[0] : countGet[0];
                before(m, get, insn(Opcodes.ACONST_NULL));
                replace(m, get, hook(HOOKS, "liveRod", rodDesc));
                grow(m, 1, 0);
            }
            replace(scram, drop[0], hook(HOOKS, "dropRod", "(Ljava/lang/Object;Z)V"));
            replace(count, active[0], hook(HOOKS, "rodActive", "(Ljava/lang/Object;)Z"));
            replace(all2, values[0], hook(HOOKS, "liveRods", "(Ljava/lang/Object;)Ljava/util/Collection;"));
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/RadiationEffects", "Radiation effects are applied on the server only (contact dosing also rolled random effects on the client; BUGS.md #2157)", (c, a) -> {
            MethodNode m = a.method("applyEffects");
            if (m == null || (m.access & Opcodes.ACC_STATIC) != 0 || !m.desc.endsWith(")Z") || org.objectweb.asm.Type.getArgumentTypes(m.desc).length != 2
                    || a.method("mcc$applyEffects") != null) return false;
            MethodNode wrapper = new MethodNode(m.access, m.name, m.desc, m.signature, m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
            m.name = "mcc$applyEffects";
            wrapper.instructions.add(aload(0));
            wrapper.instructions.add(aload(1));
            wrapper.instructions.add(aload(2));
            wrapper.instructions.add(hook(HOOKS, "applyEffects", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z"));
            wrapper.instructions.add(insn(Opcodes.IRETURN));
            wrapper.maxStack = 3;
            wrapper.maxLocals = 3;
            c.methods.add(wrapper);
            return true;
        }));
        return all;
    }
}
