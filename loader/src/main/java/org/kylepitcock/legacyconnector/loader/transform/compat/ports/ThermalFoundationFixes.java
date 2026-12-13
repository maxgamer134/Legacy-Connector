package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: Thermal Foundation 1.2.x (1.7.10). */
final class ThermalFoundationFixes {
    private static final String P = "cofh/thermalfoundation/";

    private ThermalFoundationFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.add(PortFix.of(P + "fluid/BlockFluidAerotheum", "Aerotheum slows entities moving in any direction (it capped only positive x/z motion)", (c, a) -> {
            MethodNode m = a.method("onEntityCollidedWithBlock");
            List<AbstractInsnNode[]> caps = new ArrayList<>();
            for (String f : new String[] {"motionX", "motionZ"}) {
                AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, f), ldc(0.1d), op(Opcodes.DCMPL));
                if (r == null) return false;
                caps.add(r);
            }
            for (AbstractInsnNode[] r : caps) {
                FieldInsnNode get = (FieldInsnNode) r[1];
                int entity = ((org.objectweb.asm.tree.VarInsnNode) r[0]).var;
                // entity.motion = clampAbs(entity.motion, 0.1) before the original one-sided test, which then never fires
                before(m, r[0], aload(entity), aload(entity), new FieldInsnNode(Opcodes.GETFIELD, get.owner, get.name, get.desc), cst(0.1d),
                        hook("PortHooks", "clampAbs", "(DD)D"), new FieldInsnNode(Opcodes.PUTFIELD, get.owner, get.name, get.desc));
            }
            grow(m, 4, 0);
            return true;
        }));
        all.add(PortFix.of(P + "fluid/BlockFluidEnder", "Resonant ender teleports entities to the centre of a block, not onto its corner", (c, a) -> {
            MethodNode m = a.method("onEntityCollidedWithBlock");
            AbstractInsnNode[] r = one(m, op(Opcodes.ILOAD), op(Opcodes.I2D), op(Opcodes.ILOAD), op(Opcodes.I2D), op(Opcodes.ILOAD), op(Opcodes.I2D),
                    call("teleportEntityTo"));
            if (r == null) return false;
            after(m, r[1], cst(0.5d), insn(Opcodes.DADD));
            after(m, r[5], cst(0.5d), insn(Opcodes.DADD));
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "gui/container/ContainerLexiconTransmute", "The lexicon's transmute screen gives back the output slot when it closes (it was deleted)", (c, a) -> {
            MethodNode m = a.method("onContainerClosed");
            AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), call("onContainerClosed"));
            if (r == null || r[2].getOpcode() != Opcodes.INVOKESPECIAL || !a.hasField("lexiconInv")) return false;
            FieldInsnNode inv = new FieldInsnNode(Opcodes.GETFIELD, c.name, "lexiconInv", c.fields.stream().filter(f -> f.name.equals("lexiconInv")).findFirst().get().desc);
            after(m, r[2], aload(0), inv, aload(1), insn(Opcodes.ICONST_1),
                    hook("PortHooks", "returnSlot", "(Ljava/lang/Object;" + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + "I)V"));
            grow(m, 3, 0);
            return true;
        }));
        all.add(PortFix.of(P + "gui/container/ContainerLexiconTransmute", "Transmuted ores stack in the output slot (the stacks were compared by identity)", (c, a) -> {
            MethodNode m = a.method("canTransmute", "()Z");
            AbstractInsnNode[] r = one(m, callOn("java/lang/Object", "equals"));
            if (r == null) return false;
            replace(m, r[0], hook("PortHooks", "sameStack", "(Ljava/lang/Object;Ljava/lang/Object;)Z"));
            return true;
        }));
        for (String bolt : new String[] {"Blizz", "Blitz", "Basalz", "Blaze"}) {
            all.add(PortFix.of(P + "entity/projectile/Entity" + bolt + "Bolt", "Elemental bolts show their impact particles (they were spawned on the server, where nobody sees them)", (c, a) -> {
                MethodNode m = a.method("onImpact");
                List<AbstractInsnNode[]> calls = find(m, callOn("net/minecraft/world/World", "spawnParticle"));
                if (calls.isEmpty()) return false;
                for (AbstractInsnNode[] r : calls) {
                    MethodInsnNode call = (MethodInsnNode) r[0];
                    replace(m, call, hook("PortHooks", "particle", "(" + a.mcDesc("net/minecraft/world/World") + call.desc.substring(1)));
                }
                return true;
            }));
        }
        for (String mob : new String[] {"Blizz", "Blitz", "Basalz"}) {
            all.add(PortFix.of(P + "entity/monster/Entity" + mob, "Elementals spawn with a spawn light level of 0 in the config instead of crashing (nextInt(0))", (c, a) -> {
                MethodNode m = a.method("isValidLightLevel", "()Z");
                AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "spawnLightLevel"), callOn("java/util/Random", "nextInt"));
                if (r == null) return false;
                replace(m, r[1], hook("PortHooks", "nextInt", "(Ljava/util/Random;I)I"));
                return true;
            }));
        }
        all.add(PortFix.of(P + "item/VanillaEquipment", "Thermal Foundation's bows shoot as fast as a vanilla bow: it set CoFH's arrow speed multiplier to 1, "
                + "where CoFH's bow takes 2 as vanilla speed (CoFH's own default), so every bow shot at half speed and damage", (c, a) -> {
            int changed = 0;
            for (MethodNode m : c.methods) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i instanceof MethodInsnNode call && call.name.equals("setArrowSpeed") && call.desc.endsWith("(F)Lcofh/core/item/tool/ItemBowAdv;")) {
                        before(m, call, cst(2.0F), insn(Opcodes.FMUL));
                        grow(m, 1, 0);
                        changed++;
                    }
                }
            }
            return changed > 0;
        }));
        return all;
    }
}
