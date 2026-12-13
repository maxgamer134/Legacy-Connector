package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: Redstone Armory (tehnut, 1.7.10). */
final class RedstoneArmoryFixes {
    private static final String P = "tehnut/redstonearmory/";
    private static final String HOOKS = "RedstoneArmoryHooks";
    private static final String GELID = P + "items/tools/gelidenderium/";

    private RedstoneArmoryFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        for (String tool : new String[] {"ItemAxeGelidEnderium", "ItemPickaxeGelidEnderium", "ItemShovelGelidEnderium", "ItemSickleGelidEnderium"}) {
            all.add(PortFix.of(GELID + tool, "Gelid Enderium diggers hit with their declared damage (their own field shadowed the Flux one the hit reads)", (c, a) -> {
                if (!c.superName.startsWith("cofh/redstonearsenal/item/tool/")) return false;
                int n = 0;
                for (MethodNode m : c.methods) {
                    if (!m.name.equals("<init>")) continue;
                    for (AbstractInsnNode[] r : find(m, op(Opcodes.ALOAD), any(), field(Opcodes.PUTFIELD, "damage"))) {
                        if (!((FieldInsnNode) r[2]).owner.equals(c.name) || intValue(r[1]) == null) continue;
                        before(m, r[2], insn(Opcodes.DUP2), hook(HOOKS, "toolDamage", "(Ljava/lang/Object;I)V"));
                        grow(m, 2, 0);
                        n++;
                    }
                }
                return n == 1;
            }));
        }
        all.add(PortFix.of(GELID + "ItemPickaxeGelidEnderium", "A sneaking Gelid Enderium pickaxe pays its energy for a block (it broke blocks for free)", (c, a) -> {
            MethodNode m = a.method("onBlockStartBreak");
            AbstractInsnNode[] r = one(m, call("isSneaking"), op(Opcodes.IFNE));
            if (r == null) return false;
            LabelNode sneak = ((JumpInsnNode) r[1]).label;
            AbstractInsnNode ret = next(sneak);
            if (ret == null || ret.getOpcode() != Opcodes.ICONST_0 || next(ret).getOpcode() != Opcodes.IRETURN) return false;
            replace(m, ret, aload(0), aload(1), aload(5),
                    hook(HOOKS, "sneakBreak", "(Ljava/lang/Object;" + a.mcDesc("net/minecraft/item/ItemStack") + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + ")Z"));
            grow(m, 3, 0);
            return true;
        }));
        all.add(PortFix.of(GELID + "ItemAxeGelidEnderium", "The Gelid Enderium axe pays for lightning only when it called lightning", (c, a) -> {
            MethodNode m = a.method("onItemUse");
            // the pay block at the end: if (!creative) useEnergy(stack, false); return true;
            AbstractInsnNode[] pay = one(m, load(Opcodes.ALOAD, 2), field(Opcodes.GETFIELD, "capabilities"), field(Opcodes.GETFIELD, "isCreativeMode"),
                    op(Opcodes.IFNE), load(Opcodes.ALOAD, 0), load(Opcodes.ALOAD, 1), op(Opcodes.ICONST_0), call("useEnergy"), op(Opcodes.POP),
                    op(Opcodes.ICONST_1), op(Opcodes.IRETURN));
            if (pay == null) return false;
            LabelNode payLabel = labelBefore(pay[0]);
            LabelNode skipLabel = ((JumpInsnNode) pay[3]).label;
            if (payLabel == null || next(skipLabel) != pay[9]) return false;
            // the four tests that skip the lightning (config off, too little energy, not empowered, too little charge) jump past the pay
            List<JumpInsnNode> skips = new ArrayList<>();
            for (AbstractInsnNode i : code(m)) {
                if (i instanceof JumpInsnNode j && j.label == payLabel && (j.getOpcode() == Opcodes.IFEQ || j.getOpcode() == Opcodes.IF_ICMPLT)) skips.add(j);
            }
            if (skips.size() != 4) return false;
            for (JumpInsnNode j : skips) j.label = skipLabel;
            return true;
        }));
        all.add(PortFix.of(P + "items/armor/ItemEnderiumArmor", "Enderium armour absorbs flux damage with its own declared ratio (0.5; the Flux armour's static was used)", (c, a) -> {
            String props = a.mc("net/minecraftforge/common/ISpecialArmor$ArmorProperties");
            String desc = "(" + a.mcDesc("net/minecraft/entity/EntityLivingBase") + a.mcDesc("net/minecraft/item/ItemStack")
                    + a.mcDesc("net/minecraft/util/DamageSource") + "DI)L" + props + ";";
            String base = "cofh/redstonearsenal/item/armor/ItemArmorRF";
            if (!c.superName.equals(base) || a.method("getProperties", desc) != null) return false;
            if (c.fields.stream().noneMatch(f -> f.name.equals("FLUX") && f.desc.equals("L" + props + ";"))) return false;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getProperties", desc, null, null);
            m.instructions.add(aload(0));
            m.instructions.add(aload(1));
            m.instructions.add(aload(2));
            m.instructions.add(aload(3));
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DLOAD, 4));
            m.instructions.add(iload(6));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, base, "getProperties", desc, false));
            m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, base, "FLUX", "L" + props + ";"));
            m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, c.name, "FLUX", "L" + props + ";"));
            m.instructions.add(hook(HOOKS, "ownFlux", "(L" + props + ";L" + props + ";L" + props + ";)L" + props + ";"));
            m.instructions.add(insn(Opcodes.ARETURN));
            m.maxStack = 7;
            m.maxLocals = 7;
            c.methods.add(m);
            return true;
        }));
        all.add(PortFix.of(P + "blocks/BlockInvisible$TileInvisible", "Invisible light/redstone blocks look for players in a box centred on them (it ran from the block to +4)", (c, a) -> {
            MethodNode m = a.method("updateEntity", "()V");
            AbstractInsnNode[] r = one(m, call("getBoundingBox", "(DDDDDD)" + a.mcDesc("net/minecraft/util/AxisAlignedBB")));
            if (r == null) return false;
            replace(m, r[0], hook(HOOKS, "centredBox", "(DDDDDD)" + a.mcDesc("net/minecraft/util/AxisAlignedBB")));
            return true;
        }));
        all.add(PortFix.of(P + "items/tools/ItemPotahoeFluxed", "The Fluxed Potahoe pays its energy only for a block it tilled", (c, a) -> {
            MethodNode m = a.method("onItemUse");
            AbstractInsnNode[] pay = one(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), field(Opcodes.GETSTATIC, "send"), op(Opcodes.ICONST_0), call("extractEnergy"));
            AbstractInsnNode[] sup = one(m, call("onItemUse"), op(Opcodes.IRETURN));
            if (pay == null || sup == null || sup[0].getOpcode() != Opcodes.INVOKESPECIAL) return false;
            FieldInsnNode send = (FieldInsnNode) pay[2];
            replace(m, pay[2], insn(Opcodes.ICONST_0)); // the up-front charge takes nothing
            after(m, sup[0], aload(0), aload(1), aload(2), new FieldInsnNode(Opcodes.GETSTATIC, send.owner, send.name, send.desc),
                    hook(HOOKS, "potahoePay", "(ZLjava/lang/Object;" + a.mcDesc("net/minecraft/item/ItemStack") + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + "I)Z"));
            grow(m, 4, 0);
            return true;
        }));
        all.add(PortFix.of(P + "items/tools/ItemPotahoeFluxed", "An emptied Fluxed Potahoe turns into baked potatoes only in a player's inventory, dropping what does not fit", (c, a) -> {
            String desc = "(" + a.mcDesc("net/minecraft/item/ItemStack") + a.mcDesc("net/minecraft/world/World") + a.mcDesc("net/minecraft/entity/Entity") + "IZ)V";
            MethodNode m = a.method("onUpdate", desc);
            if (one(m, field(Opcodes.GETSTATIC, "baked_potato")) == null || one(m, call("decrStackSize")) == null) return false;
            delegate(m, HOOKS, "potahoeUpdate", "(Ljava/lang/Object;" + desc.substring(1));
            return true;
        }));
        all.add(PortFix.of(P + "items/armor/ItemRedstoneArmor", "Redstone boots on redstone wire put their invisible redstone only into air, and find the feet with floor (below y 0 too)", (c, a) -> {
            MethodNode m = a.method("onArmorTick");
            AbstractInsnNode[] wire = one(m, op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "invisiRedstone"),
                    call("setBlock"));
            AbstractInsnNode[] y = one(m, field(Opcodes.GETFIELD, "posY"), op(Opcodes.D2I));
            if (wire == null || y == null) return false;
            replace(m, wire[5], hook(HOOKS, "setIfAir", "(" + a.mcDesc("net/minecraft/world/World") + "III" + a.mcDesc("net/minecraft/block/Block") + ")Z"));
            before(m, y[1], new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "floor", "(D)D", false));
            return true;
        }));
        all.add(PortFix.of(P + "items/armor/ItemLumiumArmor", "Lumium armour finds the player's feet with floor (below y 0 too)", (c, a) -> {
            MethodNode m = a.method("onArmorTick");
            AbstractInsnNode[] y = one(m, field(Opcodes.GETFIELD, "posY"), op(Opcodes.D2I));
            if (y == null) return false;
            before(m, y[1], new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "floor", "(D)D", false));
            return true;
        }));
        return all;
    }

    /** The label right before {@code insn} (skipping line numbers and frames), or null. */
    static LabelNode labelBefore(AbstractInsnNode insn) {
        for (AbstractInsnNode i = insn.getPrevious(); i != null && !real(i); i = i.getPrevious()) {
            if (i instanceof LabelNode l) return l;
        }
        return null;
    }
}
